package co.com.canalavuuna.api.rest.youtube.dto;

import co.com.canalavuuna.usecase.youtube.GetPlaylistUseCase;

import java.util.List;

public record PlaylistDetailResponse(PlaylistResponse playlist, List<VideoResponse> videos) {

    public static PlaylistDetailResponse from(GetPlaylistUseCase.PlaylistWithVideos result) {
        return new PlaylistDetailResponse(PlaylistResponse.from(result.playlist()),
                result.videos().stream().map(VideoResponse::from).toList());
    }
}
