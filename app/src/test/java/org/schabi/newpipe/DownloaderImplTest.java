package org.schabi.newpipe;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.schabi.newpipe.extractor.downloader.Request;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

public class DownloaderImplTest {

    @Test
    public void settingANullCookieRemovesItInsteadOfFailing() {
        final DownloaderImpl downloader = DownloaderImpl.init(null);
        downloader.setCookie("key", "value");

        downloader.setCookie("key", null);

        assertNull(downloader.getCookie("key"));
    }

    @Test
    public void settingANullCookieWhichWasNeverSetIsAllowed() {
        // What the app does at launch when the recaptcha cookies preference was never set
        final DownloaderImpl downloader = DownloaderImpl.init(null);

        downloader.setCookie("key", null);

        assertNull(downloader.getCookie("key"));
    }

    @Test
    public void mergeCookiesKeepsTheCookiesOfTheAppWhenTheHeaderHasOthers() {
        assertEquals("PREF=f2=8000000; SOCS=CAE=",
                DownloaderImpl.mergeCookies("PREF=f2=8000000", List.of("SOCS=CAE=")));
    }

    @Test
    public void mergeCookiesUsesTheHeaderWhenThereAreNoCookiesOfTheApp() {
        assertEquals("SOCS=CAE=", DownloaderImpl.mergeCookies("", List.of("SOCS=CAE=")));
    }

    @Test
    public void mergeCookiesUsesTheAppCookiesWhenTheHeaderIsEmpty() {
        assertEquals("a=1; b=2", DownloaderImpl.mergeCookies("a=1; b=2", List.of()));
    }

    @Test
    public void mergeCookiesPrefersTheValueOfTheHeaderForTheSameCookie() {
        assertEquals("a=header; b=2",
                DownloaderImpl.mergeCookies("a=app; b=2", List.of("a=header")));
    }

    @Test
    public void mergeCookiesRemovesDuplicatesAndSplitsSeveralValues() {
        assertEquals("a=1; b=2; c=3",
                DownloaderImpl.mergeCookies("a=1; b=2", List.of("b=2; c=3", "a=1")));
    }

    @Test
    public void mergeCookiesKeepsEqualsSignsInValues() {
        assertEquals("PREF=f2=8000000&tz=Europe/Paris",
                DownloaderImpl.mergeCookies("", List.of("PREF=f2=8000000&tz=Europe/Paris")));
    }

    @Test
    public void mergeCookiesReturnsAnEmptyStringWithoutCookies() {
        assertEquals("", DownloaderImpl.mergeCookies("", List.of()));
    }

    @Test
    public void isCookieUrlRequiresHttpsAndAllowedDomain() {
        assertTrue(DownloaderImpl.isCookieUrl("https://www.youtube.com/youtubei/v1/player"));
        assertTrue(DownloaderImpl.isCookieUrl("https://youtube.com/"));
        assertTrue(DownloaderImpl.isCookieUrl("https://accounts.google.com/ServiceLogin"));
        assertFalse(DownloaderImpl.isCookieUrl("http://www.youtube.com/watch?v=1"));
        assertFalse(DownloaderImpl.isCookieUrl("https://evil-youtube.com/"));
        assertFalse(DownloaderImpl.isCookieUrl("https://example.com/"));
        assertFalse(DownloaderImpl.isCookieUrl(null));
    }

    @Test
    public void executeStripsSessionHeadersForNonCookieOrigins() throws Exception {
        final DownloaderImpl downloader = DownloaderImpl.init(null);
        final List<String> receivedHeaders = new CopyOnWriteArrayList<>();

        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            final Thread acceptThread = new Thread(() -> {
                try (Socket client = server.accept();
                     BufferedReader reader = new BufferedReader(
                             new InputStreamReader(client.getInputStream(),
                                     StandardCharsets.UTF_8));
                     OutputStream out = client.getOutputStream()) {
                    String line;
                    while ((line = reader.readLine()) != null && !line.isEmpty()) {
                        receivedHeaders.add(line.toLowerCase(Locale.ROOT));
                    }
                    out.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok"
                            .getBytes(StandardCharsets.UTF_8));
                    out.flush();
                } catch (final Exception ignored) {
                }
            });
            acceptThread.start();

            final String url = "http://127.0.0.1:" + server.getLocalPort() + "/test";
            downloader.execute(Request.newBuilder()
                    .get(url)
                    .headers(Map.of(
                            "Cookie", List.of("SAPISID=secret"),
                            "Authorization", List.of("SAPISIDHASH 1_abc"),
                            "X-Goog-AuthUser", List.of("0"),
                            "X-Goog-PageId", List.of("123"),
                            "X-Custom-Header", List.of("kept")))
                    .build());
            acceptThread.join(5000);
        }

        assertTrue(receivedHeaders.stream().anyMatch(h -> h.startsWith("x-custom-header:")));
        assertFalse(receivedHeaders.stream().anyMatch(h -> h.startsWith("cookie:")));
        assertFalse(receivedHeaders.stream().anyMatch(h -> h.startsWith("authorization:")));
        assertFalse(receivedHeaders.stream().anyMatch(h -> h.startsWith("x-goog-authuser:")));
        assertFalse(receivedHeaders.stream().anyMatch(h -> h.startsWith("x-goog-pageid:")));
    }
}
