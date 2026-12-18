package dev.sergeylord.update;

/** Свежий релиз с GitHub. */
public record GitHubRelease(
        String tagName,
        String name,
        String zipName,
        String zipUrl
) {
}
