package com.my.rnbarsic;

import android.content.Context;
import android.util.Log;

public class DirectUrlParser implements SiteParser {
	private static final String TAG = "DirectUrlParser";
	private static final String SOURCE_NAME = "Прямая ссылка";
	private ParserLogger logger;
	
	private void initLogger(Context context) {
		if (logger == null && context != null) {
			logger = new ParserLogger(context, TAG);
			logger.log("DirectUrlParser initialized");
		}
	}
	
	@Override
	public void extractMediaUrl(String pageUrl, Context context, MediaUrlCallback callback) {
		if (callback == null) return;
		initLogger(context);
		logger.log("Direct URL: " + pageUrl);
		callback.onResult(pageUrl);
	}
	
	@Override
	public void extractWithType(String pageUrl, Context context, MediaUrlRouter.ResolutionCallback callback) {
		if (callback == null) return;
		initLogger(context);
		logger.log("Direct URL with type: " + pageUrl);
		
		if (pageUrl.endsWith(".m3u8")) {
			callback.onResult(MediaUrlRouter.ResolutionResult.hls(pageUrl, SOURCE_NAME));
		} else if (pageUrl.endsWith(".jpg") || pageUrl.endsWith(".jpeg") ||
		pageUrl.endsWith(".png") || pageUrl.endsWith(".gif") ||
		pageUrl.endsWith(".webp") || pageUrl.endsWith(".mp4") ||
		pageUrl.endsWith(".mp3") || pageUrl.endsWith(".pdf")) {
			callback.onResult(MediaUrlRouter.ResolutionResult.direct(pageUrl, SOURCE_NAME));
			} else {
			callback.onResult(MediaUrlRouter.ResolutionResult.direct(pageUrl, SOURCE_NAME));
		}
	}
}