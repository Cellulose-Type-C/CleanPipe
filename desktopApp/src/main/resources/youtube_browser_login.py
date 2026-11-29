#!/usr/bin/env python3
"""
Ephemeral YouTube browser login helper for CleanPipe Linux Desktop.
Prefers PySide6 QtWebEngine (Chromium) so Google Passkeys/2FA/Sign-In work natively,
and falls back to GTK3 + WebKit2 4.1 when QtWebEngine is unavailable.

Outputs exactly one JSON object to stdout:
  {"ok": true, "cookies": {"NAME": "VALUE", ...}, "dataSyncId": "..." | null}
  {"ok": false, "cancelled": true}
  {"ok": false, "error": "..."}
"""

import json
import os
import re
import sys
from urllib.parse import urlparse

LOGIN_URL = (
    "https://accounts.google.com/ServiceLogin?service=youtube&continue="
    "https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3D%252F"
)

DATASYNC_ID_SCRIPT = (
    "(function(){try{var c=window.ytcfg;var v=c&&c.get?c.get('DATASYNC_ID'):null;"
    "return v?String(v):null;}catch(e){return null;}})()"
)


def is_signed_in_landing_page(url: str) -> bool:
    try:
        parsed = urlparse(url)
    except Exception:
        return False
    host = (parsed.hostname or "").lower()
    on_youtube = host == "youtube.com" or host.endswith(".youtube.com")
    return (
        parsed.scheme == "https"
        and on_youtube
        and not host.startswith("accounts.")
        and not (parsed.path or "").startswith("/signin")
    )


def has_session(cookies: dict[str, str]) -> bool:
    return "SAPISID" in cookies or "__Secure-3PAPISID" in cookies


def is_relevant_domain(domain: str) -> bool:
    d = domain.lstrip(".").lower()
    return (
        d == "youtube.com"
        or d.endswith(".youtube.com")
        or d == "google.com"
        or d.endswith(".google.com")
    )


def emit(payload: dict) -> None:
    sys.stdout.write(json.dumps(payload) + "\n")
    sys.stdout.flush()


def run_qt_webengine() -> int:
    from PySide6.QtCore import Qt, QTimer, QUrl
    from PySide6.QtWebEngineCore import QWebEnginePage, QWebEngineProfile
    from PySide6.QtWebEngineWidgets import QWebEngineView
    from PySide6.QtWidgets import (
        QApplication,
        QHBoxLayout,
        QLabel,
        QMainWindow,
        QPushButton,
        QVBoxLayout,
        QWidget,
    )

    app = QApplication(sys.argv)
    # Ephemeral off-the-record profile: nothing is written to disk.
    profile = QWebEngineProfile()
    clean_ua = re.sub(r"QtWebEngine/[\d.]+\s*", "", profile.httpUserAgent())
    profile.setHttpUserAgent(clean_ua)
    profile.setPersistentCookiesPolicy(QWebEngineProfile.PersistentCookiesPolicy.NoPersistentCookies)

    cookies_by_name: dict[str, str] = {}
    store = profile.cookieStore()

    def on_cookie_added(cookie) -> None:
        domain = cookie.domain() or ""
        if is_relevant_domain(domain):
            name = bytes(cookie.name()).decode("utf-8", errors="replace")
            value = bytes(cookie.value()).decode("utf-8", errors="replace")
            if name:
                cookies_by_name[name] = value

    def on_cookie_removed(cookie) -> None:
        domain = cookie.domain() or ""
        if is_relevant_domain(domain):
            name = bytes(cookie.name()).decode("utf-8", errors="replace")
            cookies_by_name.pop(name, None)

    store.cookieAdded.connect(on_cookie_added)
    store.cookieRemoved.connect(on_cookie_removed)

    state = {"completed": False, "checking": False}

    class SafePage(QWebEnginePage):
        def createWindow(self, _window_type):
            # Keep auth popups inside the same page.
            return self

        def acceptNavigationRequest(self, url, nav_type, is_main_frame):
            if url.scheme() not in ("https", "http", "about", "data"):
                return False
            return super().acceptNavigationRequest(url, nav_type, is_main_frame)

    window = QMainWindow()
    window.setWindowTitle("Sign in to YouTube — CleanPipe")
    window.resize(980, 720)

    container = QWidget()
    layout = QVBoxLayout(container)
    layout.setContentsMargins(0, 0, 0, 0)
    layout.setSpacing(0)

    banner = QWidget()
    banner.setStyleSheet("background-color: #181818; color: #eaeaea; border-bottom: 1px solid #303030;")
    banner_layout = QHBoxLayout(banner)
    banner_layout.setContentsMargins(12, 8, 12, 8)
    back_btn = QPushButton("← Back")
    back_btn.setStyleSheet("background: #2a2a2a; color: #fff; border: none; padding: 5px 10px; border-radius: 4px;")
    info_label = QLabel("Private ephemeral login — closes automatically once YouTube sign-in finishes")
    status_label = QLabel("")
    status_label.setStyleSheet("color: #ff6b6b;")
    banner_layout.addWidget(back_btn)
    banner_layout.addWidget(info_label, 1)
    banner_layout.addWidget(status_label)
    layout.addWidget(banner)

    view = QWebEngineView()
    page = SafePage(profile, view)
    view.setPage(page)
    layout.addWidget(view, 1)
    window.setCentralWidget(container)
    back_btn.clicked.connect(view.back)

    def try_complete() -> None:
        if state["completed"] or state["checking"]:
            return
        url_str = view.url().toString()
        if not is_signed_in_landing_page(url_str) or not has_session(cookies_by_name):
            return
        state["checking"] = True
        status_label.setText("Completing sign-in...")

        def handle_js(result) -> None:
            if state["completed"]:
                return
            state["completed"] = True
            data_sync_id = str(result) if isinstance(result, str) and result else None
            snapshot = dict(cookies_by_name)
            store.deleteAllCookies()
            emit({"ok": True, "cookies": snapshot, "dataSyncId": data_sync_id})
            window.close()
            app.quit()

        page.runJavaScript(DATASYNC_ID_SCRIPT, handle_js)

    def on_load_finished(_ok: bool) -> None:
        if not state["completed"] and is_signed_in_landing_page(view.url().toString()):
            QTimer.singleShot(350, try_complete)

    def on_url_changed(_url: QUrl) -> None:
        if not state["completed"] and is_signed_in_landing_page(view.url().toString()):
            QTimer.singleShot(500, try_complete)

    view.loadFinished.connect(on_load_finished)
    view.urlChanged.connect(on_url_changed)

    def on_about_to_quit() -> None:
        store.deleteAllCookies()

    app.aboutToQuit.connect(on_about_to_quit)
    window.show()
    view.setUrl(QUrl(LOGIN_URL))
    app.exec()

    if not state["completed"]:
        emit({"ok": False, "cancelled": True})
    return 0


def run_webkit2gtk() -> int:
    import gi

    gi.require_version("Gtk", "3.0")
    gi.require_version("WebKit2", "4.1")
    from gi.repository import GLib, Gtk, WebKit2

    web_ctx = WebKit2.WebContext.new_ephemeral()
    cookie_mgr = web_ctx.get_cookie_manager()

    state = {"completed": False, "checking": False}

    window = Gtk.Window(title="Sign in to YouTube — CleanPipe")
    window.set_default_size(980, 720)

    vbox = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=0)
    window.add(vbox)

    header = Gtk.Label(label="Private ephemeral login — closes automatically once YouTube sign-in finishes")
    header.set_margin_top(6)
    header.set_margin_bottom(6)
    vbox.pack_start(header, False, False, 0)

    webview = WebKit2.WebView.new_with_context(web_ctx)
    settings = webview.get_settings()
    settings.set_enable_javascript(True)
    vbox.pack_start(webview, True, True, 0)

    def finish_with_cookies() -> None:
        def on_cookies(mgr, res) -> None:
            try:
                soup_cookies = mgr.get_cookies_finish(res)
            except Exception as exc:
                emit({"ok": False, "error": f"Failed to read cookies: {exc}"})
                Gtk.main_quit()
                return

            cookies_map: dict[str, str] = {}
            for c in soup_cookies:
                cookies_map[c.get_name()] = c.get_value()

            if not has_session(cookies_map):
                state["checking"] = False
                return

            def on_js(wv, js_res) -> None:
                data_sync_id = None
                try:
                    val = wv.run_javascript_finish(js_res).get_js_value()
                    if val and val.is_string():
                        s = val.to_string()
                        if s:
                            data_sync_id = s
                except Exception:
                    pass
                state["completed"] = True
                emit({"ok": True, "cookies": cookies_map, "dataSyncId": data_sync_id})
                Gtk.main_quit()

            webview.run_javascript(DATASYNC_ID_SCRIPT, None, on_js)

        cookie_mgr.get_cookies("https://www.youtube.com", None, on_cookies)

    def on_load_changed(wv, load_event) -> None:
        if load_event == WebKit2.LoadEvent.FINISHED and not state["completed"] and not state["checking"]:
            uri = wv.get_uri() or ""
            if is_signed_in_landing_page(uri):
                state["checking"] = True
                GLib.timeout_add(350, lambda: (finish_with_cookies(), False)[1])

    webview.connect("load-changed", on_load_changed)
    window.connect("destroy", lambda *_: Gtk.main_quit())
    window.show_all()
    webview.load_uri(LOGIN_URL)
    Gtk.main()

    if not state["completed"]:
        emit({"ok": False, "cancelled": True})
    return 0


def main() -> int:
    try:
        try:
            return run_qt_webengine()
        except ImportError:
            return run_webkit2gtk()
    except Exception as exc:
        emit({"ok": False, "error": str(exc)})
        return 1


if __name__ == "__main__":
    sys.exit(main())
