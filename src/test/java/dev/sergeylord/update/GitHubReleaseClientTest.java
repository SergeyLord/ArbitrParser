package dev.sergeylord.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GitHubReleaseClientTest {

    @Test
    void parsesLatestReleaseJson() throws Exception {
        String json = """
                {
                  "tag_name": "v1.4",
                  "name": "ArbitrParser v1.4 (Windows)",
                  "assets": [
                    {
                      "name": "notes.txt",
                      "browser_download_url": "https://example.com/notes.txt"
                    },
                    {
                      "name": "ArbitrParser-1.4-win-x64.zip",
                      "browser_download_url": "https://example.com/ArbitrParser-1.4-win-x64.zip"
                    }
                  ]
                }
                """;
        GitHubRelease r = GitHubReleaseClient.parseLatest(json);
        assertEquals("v1.4", r.tagName());
        assertEquals("ArbitrParser-1.4-win-x64.zip", r.zipName());
        assertTrue(r.zipUrl().endsWith(".zip"));
    }
}
