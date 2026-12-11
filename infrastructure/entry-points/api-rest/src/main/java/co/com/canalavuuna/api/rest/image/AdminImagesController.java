package co.com.canalavuuna.api.rest.image;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.model.image.StoryImage;
import co.com.canalavuuna.model.image.exceptions.InvalidImageException;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.usecase.image.UploadStoryImageUseCase;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/** Subida de imagenes para los capitulos (solo administrador). */
@RestController
@RequestMapping("/api/admin/images")
public class AdminImagesController {

    private final UploadStoryImageUseCase upload;

    public AdminImagesController(UploadStoryImageUseCase upload) {
        this.upload = upload;
    }

    public record ImageResponse(UUID id, String url, String contentType, long sizeBytes) {
        static ImageResponse from(StoryImage image) {
            return new ImageResponse(image.id(), image.url(), image.contentType(), image.sizeBytes());
        }
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseBuilder> upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new InvalidImageException();
        }
        return ResponseBuilder.success(ImageResponse.from(upload.execute(file.getBytes())),
                MessagesEnum.IMAGE_UPLOADED);
    }
}
