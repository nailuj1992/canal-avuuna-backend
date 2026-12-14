package co.com.canalavuuna.persistence.twitch;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TwitchChannelJpaRepository extends JpaRepository<TwitchChannelEntity, Short> {
}
