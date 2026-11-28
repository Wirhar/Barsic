package com.my.rnbarsic;

import android.net.NetworkCapabilities;
import android.net.Network;
import android.os.Build;
import android.content.Context;
import android.net.ConnectivityManager;

public class NetworkQualityDetector {
	private static final int GOOD_RSSI = -60;
	private static final int POOR_RSSI = -85;
	private static ParserLogger logger;
	
	public enum Quality { EXCELLENT, GOOD, POOR, NONE }
	
	private static void initLogger(Context context) {
		if (logger == null && context != null) {
			logger = new ParserLogger(context, "NetworkQualityDetector");
			logger.log("NetworkQualityDetector initialized");
		}
	}
	
	public static Quality getQuality(Context context) {
		initLogger(context);
		ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
		if (cm == null) {
			if (logger != null) logger.log("ConnectivityManager is null");
			return Quality.NONE;
		}
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
			Network network = cm.getActiveNetwork();
			NetworkCapabilities caps = cm.getNetworkCapabilities(network);
			if (caps == null) {
				if (logger != null) logger.log("NetworkCapabilities is null");
				return Quality.NONE;
			}
			if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
				if (logger != null) logger.log("Quality: EXCELLENT (WiFi)");
				return Quality.EXCELLENT;
				} else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
				if (logger != null) logger.log("Quality: GOOD (Cellular)");
				return Quality.GOOD;
			}
		}
		if (logger != null) logger.log("Quality: POOR (default)");
		return Quality.POOR;
	}
}