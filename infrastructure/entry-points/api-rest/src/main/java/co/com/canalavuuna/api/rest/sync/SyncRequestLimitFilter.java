package co.com.canalavuuna.api.rest.sync;

import co.com.canalavuuna.api.rest.Messages;
import co.com.canalavuuna.model.messages.MessagesEnum;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Limite de tamaño de cada peticion de la sincronizacion (los cuerpos JSON no tienen otro): una parte del documento
 * como mucho {@link #MAX_JSON_BYTES} y una imagen {@link #MAX_IMAGE_BYTES}. Se rechaza por la cabecera
 * {@code Content-Length} antes de leer nada y, si no la hay, al pasar el limite mientras se lee.
 */
@Component
public class SyncRequestLimitFilter extends OncePerRequestFilter {

    static final long MAX_JSON_BYTES = 4L * 1024 * 1024;
    static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024 + 1024;
    private static final String PREFIX = "/api/admin/sync/";

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !request.getRequestURI().startsWith(PREFIX);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        long max = request.getRequestURI().contains("/images/") ? MAX_IMAGE_BYTES : MAX_JSON_BYTES;
        long length = request.getContentLengthLong();
        if (length > max) {
            reject(response);
            return;
        }
        try {
            chain.doFilter(length >= 0 ? request : new Limited(request, max), response);
        } catch (TooLargeException e) {
            if (!response.isCommitted()) {
                response.reset();
                reject(response);
            }
        }
    }

    private static void reject(HttpServletResponse response) throws IOException {
        MessagesEnum error = MessagesEnum.SYNC_LIMIT_EXCEEDED;
        response.setStatus(error.getCode());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"code\":\"" + error.getOperationCode() + "\",\"message\":\""
                + Messages.of(error).replace("\\", "\\\\").replace("\"", "\\\"") + "\",\"data\":\"\"}");
    }

    static final class TooLargeException extends RuntimeException {
        TooLargeException() {
            super("request body too large", null, false, false);
        }
    }

    /** Cuenta lo que se lee y corta al pasar el limite (cuerpos sin Content-Length). */
    private static final class Limited extends HttpServletRequestWrapper {
        private final long max;
        private ServletInputStream stream;

        Limited(HttpServletRequest request, long max) {
            super(request);
            this.max = max;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (stream == null) {
                ServletInputStream in = super.getInputStream();
                stream = new ServletInputStream() {
                    private long read;

                    @Override
                    public int read() throws IOException {
                        int b = in.read();
                        if (b >= 0) {
                            count(1);
                        }
                        return b;
                    }

                    @Override
                    public int read(byte[] buffer, int offset, int len) throws IOException {
                        int n = in.read(buffer, offset, len);
                        if (n > 0) {
                            count(n);
                        }
                        return n;
                    }

                    private void count(int n) {
                        read += n;
                        if (read > max) {
                            throw new TooLargeException();
                        }
                    }

                    @Override
                    public boolean isFinished() {
                        return in.isFinished();
                    }

                    @Override
                    public boolean isReady() {
                        return in.isReady();
                    }

                    @Override
                    public void setReadListener(ReadListener listener) {
                        in.setReadListener(listener);
                    }
                };
            }
            return stream;
        }
    }
}
