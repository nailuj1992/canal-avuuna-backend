package co.com.canalavuuna.persistence.discord;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.gateways.DiscordChannelRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Repository
public class DiscordChannelRepositoryAdapter implements DiscordChannelRepository {

    private final DiscordChannelJpaRepository jpa;

    public DiscordChannelRepositoryAdapter(DiscordChannelJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DiscordChannel> find(DiscordPurpose purpose) {
        return jpa.findById(purpose).map(DiscordChannelRepositoryAdapter::toModel);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DiscordChannel> findAll() {
        return jpa.findAll().stream().map(DiscordChannelRepositoryAdapter::toModel)
                .sorted(Comparator.comparing(DiscordChannel::purpose)).toList();
    }

    @Override
    @Transactional
    public void save(DiscordChannel channel) {
        DiscordChannelEntity entity = jpa.findById(channel.purpose()).orElseGet(DiscordChannelEntity::new);
        entity.setPurpose(channel.purpose());
        entity.setWebhookId(channel.webhookId());
        entity.setWebhookToken(channel.webhookToken());
        entity.setGuildId(channel.guildId());
        entity.setChannelId(channel.channelId());
        entity.setWebhookName(channel.webhookName());
        entity.setConnectedAt(channel.connectedAt());
        entity.setLastError(channel.lastError());
        entity.setLastErrorAt(channel.lastErrorAt());
        jpa.save(entity);
    }

    @Override
    @Transactional
    public void delete(DiscordPurpose purpose) {
        jpa.deleteById(purpose);
    }

    @Override
    @Transactional
    public void recordResult(DiscordPurpose purpose, String webhookId, String lastError, Instant at) {
        jpa.recordResult(purpose, webhookId, lastError, lastError == null ? null : at);
    }

    private static DiscordChannel toModel(DiscordChannelEntity e) {
        return new DiscordChannel(e.getPurpose(), e.getWebhookId(), e.getWebhookToken(), e.getGuildId(),
                e.getChannelId(), e.getWebhookName(), e.getConnectedAt(), e.getLastError(), e.getLastErrorAt());
    }
}
