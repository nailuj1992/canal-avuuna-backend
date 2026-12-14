package co.com.canalavuuna.api.rest.twitch.dto;

/** {@code announceDelaySeconds}: de 0 a 600. */
public record TwitchLiveSettingsRequest(Integer announceDelaySeconds) {
}
