package com.my.rnbarsic;

import android.content.Context;
import android.net.Uri;
import android.util.Log;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class UrlNormalizer {
	private static final Pattern VALID_URL_PATTERN = Pattern.compile(
	"^(https?://)?" +
	"(([a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)*" +
	"[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?" +
	"|localhost" +
	"|127\\.0\\.0\\.1" +
	"|([0-9]{1,3}\\.){3}[0-9]{1,3})" +
	"(:[0-9]{1,5})?" +
	"(/.*)?$",
	Pattern.CASE_INSENSITIVE
	);
	private static final Pattern DOMAIN_PATTERN = Pattern.compile(
	"^(([a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)*" +
	"[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?" +
	"|localhost" +
	"|127\\.0\\.0\\.1)$",
	Pattern.CASE_INSENSITIVE
	);
	private static ParserLogger logger;
	
	private static void initLogger(Context context) {
		if (logger == null && context != null) {
			logger = new ParserLogger(context, "UrlNormalizer");
			logger.log("UrlNormalizer initialized");
		}
	}
	
	public static String normalizeUrl(String url, Context context) {
		initLogger(context);
		return normalizeUrl(url);
	}
	
	public static String normalizeUrl(String url) {
		if (url == null || url.trim().isEmpty()) {
			if (logger != null) logger.log("normalizeUrl: null or empty input");
			return null;
		}
		String normalized = url.trim();
		normalized = normalized.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]", "");
		try { normalized = URLDecoder.decode(normalized, "UTF-8"); } catch (Exception e) {}
		if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
			if (VALID_URL_PATTERN.matcher(normalized).matches()) {
				if (normalized.startsWith("localhost") || normalized.startsWith("127.0.0.1")) {
					normalized = "http://" + normalized;
					} else {
					normalized = "https://" + normalized;
				}
				} else {
				if (logger != null) logger.log("Invalid URL (no scheme and pattern mismatch): " + url);
				return null;
			}
		}
		try {
			Uri uri = Uri.parse(normalized);
			String host = uri.getHost();
			if (host != null && !host.isEmpty()) {
				host = host.toLowerCase();
				String scheme = uri.getScheme() != null ? uri.getScheme() : "https";
				String path = uri.getPath() != null ? uri.getPath() : "";
				String query = uri.getQuery() != null ? "?" + uri.getQuery() : "";
				String fragment = uri.getFragment() != null ? "#" + uri.getFragment() : "";
				normalized = scheme + "://" + host + path + query + fragment;
			}
			} catch (Exception e) {
			if (logger != null) logger.logError("Failed to parse URL", e);
		}
		if (normalized.startsWith("http://") && !normalized.contains("localhost") && !normalized.contains("127.0.0.1")) {
			String[] httpsDomains = {"google", "yandex", "mail.ru", "dzen.ru", "github", "stackoverflow", "wikipedia", "facebook", "twitter", "instagram", "youtube", "reddit", "medium", "vk.com"};
			for (String domain : httpsDomains) {
				if (normalized.contains(domain)) {
					normalized = normalized.replace("http://", "https://");
					break;
				}
			}
		}
		if (normalized.length() > 2000) normalized = normalized.substring(0, 1997) + "...";
		if (logger != null) logger.log("Normalized URL: " + normalized);
		return normalized;
	}
	
	public static boolean isValidForSaving(String url) {
		if (url == null || url.isEmpty()) return false;
		String lowerUrl = url.toLowerCase();
		if (lowerUrl.startsWith("javascript:") || lowerUrl.startsWith("data:") || lowerUrl.startsWith("file://") || lowerUrl.startsWith("about:"))
		return false;
		if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return false;
		if (url.length() > 2000) return false;
		if (url.matches(".*[\\x00-\\x1F\\x7F].*")) return false;
		return true;
	}
	
	public static boolean isTrustedDomain(String domain) {
		if (domain == null) return false;
		if (domain.equals("localhost") || domain.equals("127.0.0.1")) return true;
		String[] trusted = {"yandex.ru", "google.com", "mail.ru", "dzen.ru", "vk.com", "github.com", "stackoverflow.com", "wikipedia.org"};
		for (String t : trusted) if (domain.equals(t) || domain.endsWith("." + t)) return true;
		return false;
	}
	
	public static String getShortUrl(String url, int maxLength) {
		if (url == null) return "";
		if (url.length() <= maxLength) return url;
		return url.substring(0, maxLength - 3) + "...";
	}
}