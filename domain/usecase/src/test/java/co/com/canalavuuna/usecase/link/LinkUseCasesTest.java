package co.com.canalavuuna.usecase.link;

import co.com.canalavuuna.model.link.LinkDraft;
import co.com.canalavuuna.model.link.Platform;
import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.link.exceptions.LinkNotFoundException;
import co.com.canalavuuna.model.link.exceptions.LinkOrderMismatchException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LinkUseCasesTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryLinks repository = new InMemoryLinks();
    private final CreateLinkUseCase create = new CreateLinkUseCase(repository, UUID::randomUUID, clock);
    private final ReorderLinksUseCase reorder = new ReorderLinksUseCase(repository, clock);

    private SocialLink add(Platform platform, boolean visible) {
        return create.execute(new LinkDraft(platform, platform.name(), "https://example.com/" + platform, null,
                visible));
    }

    @Test
    void newLinksGoToTheEnd() {
        SocialLink first = add(Platform.YOUTUBE, true);
        SocialLink second = add(Platform.TWITCH, true);

        assertThat(first.getPosition()).isZero();
        assertThat(second.getPosition()).isEqualTo(1);
        assertThat(new ListLinksUseCase(repository).execute()).containsExactly(first, second);
    }

    @Test
    void publicListHidesInvisibleLinks() {
        SocialLink youtube = add(Platform.YOUTUBE, true);
        add(Platform.KICK, false);

        assertThat(new ListPublicLinksUseCase(repository).execute()).containsExactly(youtube);
        assertThat(new ListLinksUseCase(repository).execute()).hasSize(2);
    }

    @Test
    void reorderAppliesTheNewOrderInOneSave() {
        SocialLink a = add(Platform.YOUTUBE, true);
        SocialLink b = add(Platform.TWITCH, true);
        SocialLink c = add(Platform.DISCORD, true);

        reorder.execute(List.of(c.getId(), a.getId(), b.getId()));

        assertThat(new ListLinksUseCase(repository).execute()).extracting(SocialLink::getId)
                .containsExactly(c.getId(), a.getId(), b.getId());
        assertThat(repository.saveAllCalls).isEqualTo(1);
    }

    @Test
    void reorderRejectsIncompleteDuplicatedOrUnknownIds() {
        SocialLink a = add(Platform.YOUTUBE, true);
        SocialLink b = add(Platform.TWITCH, true);

        assertThatThrownBy(() -> reorder.execute(List.of(a.getId())))
                .isInstanceOf(LinkOrderMismatchException.class);
        assertThatThrownBy(() -> reorder.execute(List.of(a.getId(), a.getId())))
                .isInstanceOf(LinkOrderMismatchException.class);
        assertThatThrownBy(() -> reorder.execute(List.of(a.getId(), UUID.randomUUID())))
                .isInstanceOf(LinkOrderMismatchException.class);
        assertThatThrownBy(() -> reorder.execute(null)).isInstanceOf(LinkOrderMismatchException.class);
        assertThat(repository.saveAllCalls).isZero();
        assertThat(b.getPosition()).isEqualTo(1);
    }

    @Test
    void updateKeepsPositionAndUnknownIdsAreNotFound() {
        add(Platform.YOUTUBE, true);
        SocialLink kick = add(Platform.KICK, false);
        UpdateLinkUseCase update = new UpdateLinkUseCase(repository, clock);

        SocialLink updated = update.execute(kick.getId(),
                new LinkDraft(Platform.KICK, "Kick", "https://kick.com/avuuna", "Directos", true));

        assertThat(updated.getPosition()).isEqualTo(1);
        assertThat(updated.isVisible()).isTrue();
        assertThat(updated.getDescription()).isEqualTo("Directos");
        assertThatThrownBy(() -> update.execute(UUID.randomUUID(),
                new LinkDraft(Platform.KICK, "Kick", "https://kick.com/avuuna", null, true)))
                .isInstanceOf(LinkNotFoundException.class);
    }

    @Test
    void deleteRemovesAndUnknownIdsAreNotFound() {
        SocialLink link = add(Platform.TIKTOK, true);
        DeleteLinkUseCase delete = new DeleteLinkUseCase(repository);

        delete.execute(link.getId());

        assertThat(repository.byId).isEmpty();
        assertThatThrownBy(() -> delete.execute(link.getId())).isInstanceOf(LinkNotFoundException.class);
    }
}
