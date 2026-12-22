package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class LinkTimeTest {

    @Test
    public void parsesYoutubeForms() {
        assertEquals(48_000, LinkTime.startMs("https://youtu.be/dQw4w9WgXcQ?t=48"));
        assertEquals(48_000, LinkTime.startMs("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=48s"));
        assertEquals(90_000, LinkTime.startMs("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1m30s"));
        assertEquals(3723_000, LinkTime.startMs("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1h2m3s"));
        assertEquals(30_000, LinkTime.startMs("https://www.youtube.com/watch?v=dQw4w9WgXcQ&start=30"));
        assertEquals(30_000, LinkTime.startMs("https://www.youtube.com/watch?v=dQw4w9WgXcQ&time_continue=30"));
        assertEquals(75_000, LinkTime.startMs("https://www.youtube.com/watch?v=dQw4w9WgXcQ#t=75"));
        assertEquals(0, LinkTime.startMs("https://youtu.be/dQw4w9WgXcQ?t=0"));
    }

    @Test
    public void facebookOnlyReadsT() {
        assertEquals(125_000, LinkTime.startMs("https://www.facebook.com/watch/?v=123456789&t=125"));
        assertEquals(-1, LinkTime.startMs("https://www.facebook.com/watch/?v=123456789&start=125"));
        assertEquals(-1, LinkTime.startMs("https://www.facebook.com/watch/?v=123456789"));
    }

    @Test
    public void rejectsBadValues() {
        assertEquals(-1, LinkTime.startMs(null));
        assertEquals(-1, LinkTime.startMs("https://youtu.be/dQw4w9WgXcQ"));
        assertEquals(-1, LinkTime.startMs("https://youtu.be/dQw4w9WgXcQ?t="));
        assertEquals(-1, LinkTime.startMs("https://youtu.be/dQw4w9WgXcQ?t=abc"));
        assertEquals(-1, LinkTime.startMs("https://youtu.be/dQw4w9WgXcQ?t=-5"));
        assertEquals(-1, LinkTime.startMs("https://youtu.be/dQw4w9WgXcQ?t=99999999999"));
        assertEquals(-1, LinkTime.parseSeconds("1m30x"));
        assertEquals(-1, LinkTime.parseSeconds(""));
    }

    @Test
    public void laterParamIsUsedWhenFirstIsBad() {
        assertEquals(20_000, LinkTime.startMs("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=zz&start=20"));
    }

    @Test
    public void youtubeShareLinkIsCanonicalWithSeconds() {
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=48s",
                LinkTime.shareLink("https://youtu.be/dQw4w9WgXcQ?si=abc&t=5", 48_900));
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=3723s",
                LinkTime.shareLink("https://m.youtube.com/watch?v=dQw4w9WgXcQ&hl=vi", 3_723_400));
    }

    @Test
    public void youtubeShareLinkWithoutSecondsWhenJustStarted() {
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                LinkTime.shareLink("https://youtu.be/dQw4w9WgXcQ?t=40", 1_999));
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=2s",
                LinkTime.shareLink("https://youtu.be/dQw4w9WgXcQ", 2_000));
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                LinkTime.shareLink("https://youtu.be/dQw4w9WgXcQ", 0));
    }

    @Test
    public void facebookShareLinkReplacesOldTime() {
        assertEquals("https://www.facebook.com/watch/?v=123&t=125",
                LinkTime.shareLink("https://www.facebook.com/watch/?v=123", 125_300));
        assertEquals("https://www.facebook.com/watch/?v=123&t=60",
                LinkTime.shareLink("https://www.facebook.com/watch/?v=123&t=5", 60_000));
        assertEquals("https://www.facebook.com/watch/?v=123",
                LinkTime.shareLink("https://www.facebook.com/watch/?v=123&t=5", 500));
        assertEquals("https://www.facebook.com/reel/123?t=30",
                LinkTime.shareLink("https://www.facebook.com/reel/123", 30_000));
    }

    @Test
    public void facebookShareLinkKeepsOtherParamsAndFragment() {
        assertEquals("https://www.facebook.com/user/videos/123?foo=1&t=44#frag",
                LinkTime.shareLink("https://www.facebook.com/user/videos/123?foo=1&t=2#frag", 44_000));
    }

    @Test
    public void shareLinkRoundTripsThroughStartMs() {
        String yt = LinkTime.shareLink("https://youtu.be/dQw4w9WgXcQ", 754_000);
        assertEquals(754_000, LinkTime.startMs(yt));
        String fb = LinkTime.shareLink("https://www.facebook.com/watch/?v=123", 754_000);
        assertEquals(754_000, LinkTime.startMs(fb));
    }

    @Test
    public void nonHttpLinkIsNull() {
        assertNull(LinkTime.shareLink(null, 10_000));
        assertNull(LinkTime.shareLink("", 10_000));
        assertNull(LinkTime.shareLink("/storage/emulated/0/a.mp4", 10_000));
    }
}
