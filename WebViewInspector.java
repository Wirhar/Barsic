package com.my.rnbarsic;

import android.content.Context;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/**
* Универсальный инспектор WebView для отслеживания и диагностики
* Расширенная версия: перехват React/Preact событий, shadow DOM, iframe,
* а также перехват postMessage с извлечением токена Google Identity Services.
*/
public class WebViewInspector {
	private static final String TAG = "WebViewInspector";
	private final WebView webView;
	private final ParserLogger logger;
	private boolean isInjected = false;
	
	public WebViewInspector(WebView webView, Context context) {
		this.webView = webView;
		this.logger = new ParserLogger(context, TAG);
		logger.log("WebViewInspector initialized");
	}
	
	/**
	* Инжектирует расширенный инспектор в WebView и все iframe
	*/
	public void inject() {
		if (isInjected || webView == null) return;
		
		String url = webView.getUrl();
		if (url != null && url.startsWith("file://")) {
			logger.log("Skipping WebViewInspector for local file");
			return;
		}
		
		String jsCode = "javascript:(function() {" +
		"if (window.__webViewInspector) return;" +
		"window.__webViewInspector = true;" +
		"console.log('[Inspector] WebView Inspector initialized');" +
		" " +
		"function sendLog(type, data) {" +
		"    try {" +
		"        var msg = JSON.stringify({type: type, data: data, timestamp: Date.now()});" +
		"        if (window.Inspector && window.Inspector.onLog) {" +
		"            window.Inspector.onLog(msg);" +
		"        }" +
		"    } catch(e) {}" +
		"}" +
		" " +
		"sendLog('debug', {msg: 'script started', url: window.location.href});" +
		" " +
		"// ========== РЕКУРСИВНЫЙ ОБХОД SHADOW DOM ==========\n" +
		"function traverseShadowRoot(root, callback) {" +
		"    if (!root) return;" +
		"    callback(root);" +
		"    var children = root.querySelectorAll ? root.querySelectorAll('*') : [];" +
		"    for (var i = 0; i < children.length; i++) {" +
		"        var child = children[i];" +
		"        if (child.shadowRoot) traverseShadowRoot(child.shadowRoot, callback);" +
		"    }" +
		"    if (root.shadowRoot) traverseShadowRoot(root.shadowRoot, callback);" +
		"}" +
		" " +
		"function getElementPath(el) {" +
		"    var path = [];" +
		"    while (el && el !== document.body && el !== document.documentElement) {" +
		"        var selector = el.tagName.toLowerCase();" +
		"        if (el.id) selector += '#' + el.id;" +
		"        else if (el.className && typeof el.className === 'string') {" +
		"            var classes = el.className.split(' ').filter(function(c) { return c && c.length > 0; });" +
		"            if (classes.length) selector += '.' + classes.join('.');" +
		"        }" +
		"        path.unshift(selector);" +
		"        el = el.parentElement;" +
		"    }" +
		"    return path.join(' > ');" +
		"}" +
		" " +
		"function triggerGoogleAuth() {" +
		"    sendLog('trigger_auth', {source: 'inspector'});" +
		"    if (window.GoogleTokenReceiver && window.GoogleTokenReceiver.startPinterestAuth) {" +
		"        window.GoogleTokenReceiver.startPinterestAuth();" +
		"    } else if (window.Android && window.Android.startPinterestAuth) {" +
		"        window.Android.startPinterestAuth();" +
		"    }" +
		"}" +
		" " +
		"// ========== ПЕРЕХВАТ postMessage (с извлечением токена) ==========\n" +
		"var originalPostMessage = window.postMessage;" +
		"window.postMessage = function(message, targetOrigin, transfer) {" +
		"    var msgType = typeof message;" +
		"    var msgStr = (msgType === 'string') ? message : JSON.stringify(message);" +
		"    sendLog('postMessage', {message: msgStr.substring(0, 500), targetOrigin: targetOrigin});" +
		"    if (msgStr && (msgStr.indexOf('credential') !== -1 || msgStr.indexOf('id_token') !== -1)) {" +
		"        try {" +
		"            var data = (msgType === 'string') ? JSON.parse(msgStr) : message;" +
		"            var token = data.credential || data.id_token || data.access_token;" +
		"            if (token && window.Android && window.Android.onTokenReceived) {" +
		"                window.Android.onTokenReceived(token, '');" +
		"                sendLog('token_sent_to_android', {token: token.substring(0, 20)});" +
		"            }" +
		"        } catch(e) {}" +
		"    }" +
		"    return originalPostMessage.call(this, message, targetOrigin, transfer);" +
		"};" +
		" " +
		"// ========== ПЕРЕХВАТ window.opener (отправка токена в родителя) ==========\n" +
		"if (window.opener) {" +
		"    sendLog('has_opener', {url: window.opener.location ? window.opener.location.href : 'unknown'});" +
		"    var token = localStorage.getItem('id_token') || sessionStorage.getItem('id_token');" +
		"    if (!token) {" +
		"        var hash = window.location.hash;" +
		"        if (hash && hash.indexOf('id_token') !== -1) {" +
		"            var match = hash.match(/id_token=([^&]+)/);" +
		"            if (match) token = decodeURIComponent(match[1]);" +
		"        }" +
		"    }" +
		"    if (token && window.opener.postMessage) {" +
		"        window.opener.postMessage({type: 'googleAuthSuccess', credential: token}, '*');" +
		"        sendLog('token_sent_to_opener', {token: token.substring(0, 20)});" +
		"    }" +
		"}" +
		" " +
		"// ========== ПЕРЕХВАТ fetch (для ответов с токеном) ==========\n" +
		"var originalFetch = window.fetch;" +
		"window.fetch = function(input, init) {" +
		"    return originalFetch.apply(this, arguments).then(function(response) {" +
		"        var cloned = response.clone();" +
		"        cloned.text().then(function(text) {" +
		"            if (text && (text.indexOf('credential') !== -1 || text.indexOf('id_token') !== -1)) {" +
		"                sendLog('fetch_response', {url: typeof input === 'string' ? input : input.url, body: text.substring(0, 500)});" +
		"                try {" +
		"                    var json = JSON.parse(text);" +
		"                    var token = json.credential || json.id_token || json.access_token;" +
		"                    if (token && window.Android && window.Android.onTokenReceived) {" +
		"                        window.Android.onTokenReceived(token, '');" +
		"                    }" +
		"                } catch(e) {}" +
		"            }" +
		"        });" +
		"        return response;" +
		"    });" +
		"};" +
		" " +
		"// ========== ПЕРЕХВАТ dispatchEvent (React) ==========\n" +
		"var originalDispatchEvent = EventTarget.prototype.dispatchEvent;" +
		"EventTarget.prototype.dispatchEvent = function(event) {" +
		"    var type = event && event.type;" +
		"    var target = this;" +
		"    if (type === 'click') {" +
		"        var info = {" +
		"            tagName: target.tagName || 'unknown'," +
		"            text: (target.innerText || target.textContent || '').substring(0, 200)," +
		"            href: target.href || null," +
		"            id: target.id || null," +
		"            className: target.className || null," +
		"            ariaLabel: target.getAttribute && target.getAttribute('aria-label') || null," +
		"            dataTestId: target.getAttribute && target.getAttribute('data-test-id') || null" +
		"        };" +
		"        sendLog('dispatched_click', info);" +
		"        var textLower = (info.text || '').toLowerCase();" +
		"        var ariaLower = (info.ariaLabel || '').toLowerCase();" +
		"        if (textLower.includes('google') || textLower.includes('continue') || " +
		"            ariaLower.includes('google') || ariaLower.includes('continue')) {" +
		"            sendLog('google_dispatched_click', info);" +
		"            triggerGoogleAuth();" +
		"        }" +
		"    }" +
		"    return originalDispatchEvent.call(this, event);" +
		"};" +
		" " +
		"// ========== ПЕРЕХВАТ addEventListener (установка своих обработчиков до React) ==========\n" +
		"var originalAddEventListener = EventTarget.prototype.addEventListener;" +
		"EventTarget.prototype.addEventListener = function(type, listener, options) {" +
		"    if (type === 'click' && !this.__inspector_listener_added) {" +
		"        this.__inspector_listener_added = true;" +
		"        var self = this;" +
		"        var wrappedListener = function(event) {" +
		"            var target = event.target || self;" +
		"            var info = {" +
		"                tagName: target.tagName || 'unknown'," +
		"                text: (target.innerText || target.textContent || '').substring(0, 200)," +
		"                href: target.href || null" +
		"            };" +
		"            sendLog('listener_click', info);" +
		"            var textLower = (info.text || '').toLowerCase();" +
		"            if (textLower.includes('google') || textLower.includes('continue')) {" +
		"                sendLog('google_listener_click', info);" +
		"                triggerGoogleAuth();" +
		"            }" +
		"            if (listener) return listener.call(this, event);" +
		"        };" +
		"        return originalAddEventListener.call(this, type, wrappedListener, options);" +
		"    }" +
		"    return originalAddEventListener.call(this, type, listener, options);" +
		"};" +
		" " +
		"// ========== ПЕРЕХВАТ document событий ==========\n" +
		"var events = ['click', 'mousedown', 'mouseup', 'touchstart', 'touchend', 'pointerdown', 'pointerup'];" +
		"for (var i = 0; i < events.length; i++) {" +
		"    document.addEventListener(events[i], function(e) {" +
		"        var target = e.target;" +
		"        if (target.shadowRoot) {" +
		"            var composedTarget = e.composedPath()[0];" +
		"            if (composedTarget) target = composedTarget;" +
		"        }" +
		"        var info = {" +
		"            type: e.type," +
		"            tagName: target.tagName," +
		"            text: (target.innerText || target.textContent || '').substring(0, 200)," +
		"            href: target.href || null," +
		"            id: target.id || null," +
		"            className: target.className || null," +
		"            ariaLabel: target.getAttribute && target.getAttribute('aria-label') || null," +
		"            dataTestId: target.getAttribute && target.getAttribute('data-test-id') || null," +
		"            role: target.getAttribute && target.getAttribute('role') || null," +
		"            x: e.clientX," +
		"            y: e.clientY," +
		"            path: getElementPath(target)" +
		"        };" +
		"        sendLog('document_' + e.type, info);" +
		"        var textLower = (info.text || '').toLowerCase();" +
		"        var ariaLower = (info.ariaLabel || '').toLowerCase();" +
		"        if (textLower.includes('google') || textLower.includes('continue') || " +
		"            ariaLower.includes('google') || ariaLower.includes('continue')) {" +
		"            sendLog('google_document_click', info);" +
		"            triggerGoogleAuth();" +
		"        }" +
		"    }, true);" +
		"}" +
		" " +
		"// ========== ПЕРЕХВАТ window.open ==========\n" +
		"var originalOpen = window.open;" +
		"window.open = function(url, name, features) {" +
		"    sendLog('window.open', {url: url, name: name, features: features});" +
		"    if (url && (url.includes('google') || url.includes('accounts') || url.includes('oauth'))) {" +
		"        triggerGoogleAuth();" +
		"    }" +
		"    return originalOpen.call(this, url, name, features);" +
		"};" +
		" " +
		"// ========== ПЕРЕХВАТ location.assign / replace ==========\n" +
		"var originalAssign = window.location.assign;" +
		"window.location.assign = function(url) {" +
		"    sendLog('location.assign', {url: url});" +
		"    if (url && (url.includes('google') || url.includes('accounts') || url.includes('oauth'))) {" +
		"        triggerGoogleAuth();" +
		"    }" +
		"    return originalAssign.call(this, url);" +
		"};" +
		"var originalReplace = window.location.replace;" +
		"window.location.replace = function(url) {" +
		"    sendLog('location.replace', {url: url});" +
		"    if (url && (url.includes('google') || url.includes('accounts') || url.includes('oauth'))) {" +
		"        triggerGoogleAuth();" +
		"    }" +
		"    return originalReplace.call(this, url);" +
		"};" +
		" " +
		"// ========== ПЕРЕХВАТ XMLHttpRequest ==========\n" +
		"var XHR = XMLHttpRequest.prototype;" +
		"var originalOpen = XHR.open;" +
		"XHR.open = function(method, url) {" +
		"    this._url = url;" +
		"    this.addEventListener('load', function() {" +
		"        if (this._url && (this._url.includes('google') || this._url.includes('accounts'))) {" +
		"            sendLog('xhr.complete', {url: this._url, status: this.status});" +
		"        }" +
		"    });" +
		"    return originalOpen.apply(this, arguments);" +
		"};" +
		" " +
		"// ========== ПЕРИОДИЧЕСКОЕ СКАНИРОВАНИЕ КНОПОК ==========\n" +
		"function findAndLogGoogleButtons() {" +
		"    var allElements = document.querySelectorAll('button, a[href], div[role=\"button\"], span[role=\"button\"]');" +
		"    var googleButtons = [];" +
		"    for (var i = 0; i < allElements.length; i++) {" +
		"        var el = allElements[i];" +
		"        var text = (el.innerText || el.textContent || '').toLowerCase();" +
		"        var aria = (el.getAttribute && el.getAttribute('aria-label') || '').toLowerCase();" +
		"        if (text.includes('google') || text.includes('continue') || " +
		"            aria.includes('google') || aria.includes('continue')) {" +
		"            googleButtons.push({" +
		"                tag: el.tagName," +
		"                text: (el.innerText || '').substring(0, 100)," +
		"                ariaLabel: el.getAttribute && el.getAttribute('aria-label')," +
		"                dataTestId: el.getAttribute && el.getAttribute('data-test-id')," +
		"                visible: el.offsetParent !== null" +
		"            });" +
		"            if (!el.hasAttribute('data-inspected')) {" +
		"                el.setAttribute('data-inspected', 'true');" +
		"                el.addEventListener('click', function(e) {" +
		"                    sendLog('captured_button_click', {text: (this.innerText || '').substring(0, 100)});" +
		"                    triggerGoogleAuth();" +
		"                }, true);" +
		"            }" +
		"        }" +
		"    }" +
		"    if (googleButtons.length) {" +
		"        sendLog('google_buttons_found', {count: googleButtons.length, buttons: googleButtons});" +
		"    }" +
		"}" +
		" " +
		"function getFullPageStructure() {" +
		"    var allButtons = [];" +
		"    function collect(root) {" +
		"        var buttons = root.querySelectorAll('button, a[href], div[role=\"button\"], span[role=\"button\"]');" +
		"        for (var i = 0; i < buttons.length; i++) {" +
		"            var btn = buttons[i];" +
		"            allButtons.push({" +
		"                tag: btn.tagName," +
		"                text: (btn.innerText || '').substring(0, 150)," +
		"                ariaLabel: btn.getAttribute && btn.getAttribute('aria-label') || null," +
		"                dataTestId: btn.getAttribute && btn.getAttribute('data-test-id') || null" +
		"            });" +
		"        }" +
		"    }" +
		"    collect(document.body);" +
		"    traverseShadowRoot(document.body, collect);" +
		"    sendLog('full_page_structure', {total: allButtons.length, buttons: allButtons});" +
		"}" +
		" " +
		"// ========== ЛОГИРОВАНИЕ И ПЕРЕХВАТ gsi/transform ==========\n" +
		"if (window.location.href.indexOf('gsi/transform') !== -1) {" +
		"    sendLog('gsi_transform_loaded', {url: window.location.href});" +
		"    setTimeout(function() {" +
		"        var token = null;" +
		"        var hash = window.location.hash;" +
		"        if (hash && hash.indexOf('id_token') !== -1) {" +
		"            var match = hash.match(/id_token=([^&]+)/);" +
		"            if (match) token = match[1];" +
		"        }" +
		"        if (!token) token = localStorage.getItem('id_token') || sessionStorage.getItem('id_token');" +
		"        if (token && window.Android && window.Android.onTokenReceived) {" +
		"            window.Android.onTokenReceived(token, '');" +
		"            sendLog('gsi_token_found', {token: token.substring(0, 20)});" +
		"        } else if (token && window.opener && window.opener.onGoogleAuthComplete) {" +
		"            window.opener.onGoogleAuthComplete(token);" +
		"        } else {" +
		"            sendLog('gsi_token_not_found', {});" +
		"        }" +
		"        setTimeout(function() { window.close(); }, 100);" +
		"    }, 500);" +
		"}" +
		" " +
		"setTimeout(function() {" +
		"    findAndLogGoogleButtons();" +
		"    getFullPageStructure();" +
		"}, 2000);" +
		"setInterval(function() {" +
		"    findAndLogGoogleButtons();" +
		"}, 3000);" +
		" " +
		"var observer = new MutationObserver(function(mutations) {" +
		"    mutations.forEach(function(mutation) {" +
		"        if (mutation.addedNodes && mutation.addedNodes.length) {" +
		"            mutation.addedNodes.forEach(function(node) {" +
		"                if (node.nodeType === 1) {" +
		"                    var text = (node.innerText || '').toLowerCase();" +
		"                    if (text.includes('google') || text.includes('continue')) {" +
		"                        sendLog('google_element_added', {tag: node.tagName, text: text.substring(0, 100)});" +
		"                    }" +
		"                }" +
		"            });" +
		"        }" +
		"    });" +
		"});" +
		"observer.observe(document.body, {childList: true, subtree: true});" +
		" " +
		"sendLog('debug', {msg: 'WebViewInspector fully initialized', url: window.location.href});" +
		"console.log('[Inspector] Enhanced WebView Inspector fully initialized');" +
		"})();";
		
		webView.evaluateJavascript(jsCode, null);
		isInjected = true;
		logger.log("WebViewInspector enhanced with postMessage interception and GIS token extraction");
	}
	
	/**
	* Добавляет JS интерфейс в WebView
	*/
	public void addJavascriptInterface() {
		if (webView != null) {
			webView.addJavascriptInterface(this, "Inspector");
			logger.log("Inspector JS interface added");
		}
	}
	
	@JavascriptInterface
	public void onLog(String jsonMessage) {
		try {
			JSONObject obj = new JSONObject(jsonMessage);
			String type = obj.getString("type");
			JSONObject data = obj.getJSONObject("data");
			
			switch (type) {
				case "debug":
				logger.log("🐛 DEBUG: " + data.optString("msg", "") + " | url=" + data.optString("url", ""));
				break;
				case "dispatched_click":
				logger.log("🎯 REACT DISPATCHED CLICK: tag=" + data.optString("tagName", "") +
				", text='" + data.optString("text", "") + "'" +
				", href=" + data.optString("href", ""));
				break;
				case "listener_click":
				logger.log("👂 LISTENER CLICK: tag=" + data.optString("tagName", "") +
				", text='" + data.optString("text", "") + "'");
				break;
				case "document_click":
				case "document_mousedown":
				case "document_touchstart":
				case "document_pointerdown":
				String tag = data.optString("tagName", "");
				String text = data.optString("text", "");
				String href = data.optString("href", "");
				String aria = data.optString("ariaLabel", "");
				String path = data.optString("path", "");
				logger.log("📄 " + type.toUpperCase() + ": tag=" + tag +
				", text='" + text + "'" +
				(href.isEmpty() ? "" : ", href=" + href) +
				(aria.isEmpty() ? "" : ", aria-label=" + aria) +
				(path.isEmpty() ? "" : ", path=" + path));
				break;
				case "google_dispatched_click":
				case "google_listener_click":
				case "google_document_click":
				logger.log("🚨 GOOGLE " + type.toUpperCase() + "! Triggering auth...");
				break;
				case "trigger_auth":
				logger.log("🔐 TriggerGoogleAuth called from: " + data.optString("source", "unknown"));
				break;
				case "google_buttons_found":
				int count = data.optInt("count", 0);
				logger.log("🔍 Found " + count + " Google-related buttons on page");
				JSONArray buttons = data.optJSONArray("buttons");
				if (buttons != null) {
					for (int i = 0; i < buttons.length(); i++) {
						JSONObject btn = buttons.getJSONObject(i);
						logger.log("  [" + i + "] " + btn.optString("tag", "") +
						": text='" + btn.optString("text", "") + "'" +
						", aria-label='" + btn.optString("ariaLabel", "") + "'" +
						", visible=" + btn.optBoolean("visible", false));
					}
				}
				break;
				case "captured_button_click":
				logger.log("🎯 CAPTURED BUTTON CLICK: " + data.optString("text", ""));
				break;
				case "window.open":
				logger.log("🪟 WINDOW.OPEN: " + data.optString("url", ""));
				break;
				case "location.assign":
				case "location.replace":
				logger.log("📍 LOCATION." + type.replace("location.", "") + ": " + data.optString("url", ""));
				break;
				case "full_page_structure":
				int total = data.optInt("total", 0);
				logger.log("📊 PAGE STRUCTURE: " + total + " interactive elements");
				JSONArray allButtons = data.optJSONArray("buttons");
				if (allButtons != null) {
					for (int i = 0; i < allButtons.length(); i++) {
						JSONObject btn = allButtons.getJSONObject(i);
						logger.log("  [" + i + "] " + btn.optString("tag", "") +
						": text='" + btn.optString("text", "") + "'" +
						", aria-label='" + btn.optString("ariaLabel", "") + "'" +
						", data-test-id='" + btn.optString("dataTestId", "") + "'");
					}
				}
				break;
				case "google_element_added":
				logger.log("✨ NEW GOOGLE ELEMENT ADDED: " + data.optString("tag", "") +
				", text='" + data.optString("text", "") + "'");
				break;
				case "fetch":
				logger.log("🌐 FETCH: " + data.optString("url", ""));
				break;
				case "xhr.complete":
				logger.log("📡 XHR: " + data.optString("url", "") + " (status=" + data.optInt("status", 0) + ")");
				break;
				case "token_sent_to_android":
				logger.log("🔐 Token sent to Android: " + data.optString("token", ""));
				break;
				case "postMessage":
				logger.log("💬 POSTMESSAGE: " + data.optString("message", "").substring(0, Math.min(200, data.optString("message", "").length())));
				break;
				default:
				logger.log("📝 " + type + ": " + data.toString());
				break;
			}
			} catch (Exception e) {
			logger.logError("Failed to parse inspector log", e);
		}
	}
}