package app.mocvideo;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class YtAdsTest {
    @Test
    public void youtubeHostsApply() {
        assertTrue(YtAds.appliesTo("youtube.com"));
        assertTrue(YtAds.appliesTo("www.youtube.com"));
        assertTrue(YtAds.appliesTo("m.youtube.com"));
        assertTrue(YtAds.appliesTo("music.youtube.com"));
        assertTrue(YtAds.appliesTo("M.YouTube.COM"));
        assertTrue(YtAds.appliesTo("m.youtube.com."));
    }

    @Test
    public void otherHostsDoNot() {
        assertFalse(YtAds.appliesTo(null));
        assertFalse(YtAds.appliesTo(""));
        assertFalse(YtAds.appliesTo("notyoutube.com"));
        assertFalse(YtAds.appliesTo("youtube.com.evil.net"));
        assertFalse(YtAds.appliesTo("youtube.com-x.net"));
        assertFalse(YtAds.appliesTo("youtu.be"));
        assertFalse(YtAds.appliesTo("youtube-nocookie.com"));
        assertFalse(YtAds.appliesTo("example.com"));
    }
}
