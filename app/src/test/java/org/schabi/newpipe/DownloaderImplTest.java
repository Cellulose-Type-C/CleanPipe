package org.schabi.newpipe;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.List;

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
}
