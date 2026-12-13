package co.com.canalavuuna.persistence.discord;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.gateways.DiscordChannelRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Repository
public class DiscordChannelRepositoryAdapter implements DiscordChannelRepository {

    private final DiscordChannelJpaRepository jpa;

    public DiscordChannelRepositoryAdapter(DiscordChannelJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DiscordChannel> find() {
        return jpa.findById(DiscordChannelEntity.SINGLETON).map(e -> new DiscordChannel(e.getWebhookId(),
                e.getWebhookToken(), e.getGuildId(), e.getChannelId(), e.getWebhookName(), e.getRoleId(),
                e.getConnectedAt(), e.getLastError(), e.getLastErrorAt()));
    }

    @Override
    @Transactional
    public void save(DiscordChannel channel) {
        DiscordChannelEntity entity = jpa.findById(DiscordChannelEntity.SINGLETON).orElseGet(DiscordChannelEntity::new);
        entity.setId(DiscordChannelEntity.SINGLETON);
        entity.setWebhookId(channel.webhookId());
        entity.setWebhookToken(channel.webhookToken());
        entity.setGuildId(channel.guildId());
        entity.setChannelId(channel.channelId());
        entity.setWebhookName(channel.webhookName());
        entity.setRoleId(channel.roleId());
        entity.setConnectedAt(channel.connectedAt());
        entity.setLastError(channel.lastError());
        entity.setLastErrorAt(channel.lastErrorAt());
        jpa.save(entity);
    }

    @Override
    @Transactional
    public void delete() {
        jpa.deleteAllInBatch();
    }

    @Override
    @Transactional
    public void recordResult(String webhookId, String lastError, Instant at) {
        jpa.recordResult(webhookId, lastError, lastError == null ? null : at);
    }
}
