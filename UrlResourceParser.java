package com.my.rnbarsic;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class UrlResourceParser {
	private final List<MAS_Url> urls = new ArrayList<>();
	private boolean hasData = false;
	
	public boolean parse(XmlPullParser parser) {
		urls.clear();
		hasData = false;
		try {
			int eventType = parser.getEventType();
			String currentTag = null;
			String currentText = null;
			while (eventType != XmlPullParser.END_DOCUMENT) {
				String tagName = parser.getName();
				switch (eventType) {
					case XmlPullParser.START_TAG:
					currentTag = tagName;
					currentText = null;
					if ("url".equals(tagName) || "item".equals(tagName) || "link".equals(tagName)) {
						String href = parser.getAttributeValue(null, "href");
						String urlAttr = parser.getAttributeValue(null, "url");
						if (href != null && !href.isEmpty()) { addUrl(href); currentTag = null; }
						else if (urlAttr != null && !urlAttr.isEmpty()) { addUrl(urlAttr); currentTag = null; }
					}
					break;
					case XmlPullParser.TEXT:
					if (currentTag != null) currentText = parser.getText();
					break;
					case XmlPullParser.END_TAG:
					if (currentTag != null && currentText != null && !currentText.trim().isEmpty()) {
						String tag = currentTag.toLowerCase();
						if ("url".equals(tag) || "link".equals(tag) || "item".equals(tag)) addUrl(currentText.trim());
					}
					currentTag = null;
					currentText = null;
					break;
				}
				eventType = parser.next();
			}
		} catch (XmlPullParserException | IOException e) { e.printStackTrace(); }
		return hasData && !urls.isEmpty();
	}
	
	private void addUrl(String url) {
		if (url != null && !url.isEmpty() && !url.startsWith("<!--") && !url.startsWith("#")) {
			urls.add(new MAS_Url(url));
			hasData = true;
		}
	}
	public List<MAS_Url> getUrls() { return urls; }
	public int getCount() { return urls.size(); }
	public List<String> getUrlStrings() { List<String> strings = new ArrayList<>(); for (MAS_Url url : urls) strings.add(url.getUrl()); return strings; }
}