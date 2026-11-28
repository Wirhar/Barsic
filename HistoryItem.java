package com.my.rnbarsic;

import java.io.Serializable;
import java.util.ArrayList;

public class HistoryItem implements Serializable {
	private String id;
	private String title;
	private String url;
	private long timestamp;
	private ArrayList<String> hilist = new ArrayList<>();
	private String currentDesc = "";
	private String savedDesc = "https://www.yandex.ru/";
	private Integer bint = 1;
	
	public HistoryItem() {
		this.timestamp = System.currentTimeMillis();
	}
	
	public HistoryItem(String title, String url) {
		this.title = title;
		this.url = url;
		this.timestamp = System.currentTimeMillis();
	}
	
	public HistoryItem(String id, String title, String url) {
		this.id = id;
		this.title = title;
		this.url = url;
		this.timestamp = System.currentTimeMillis();
	}
	
	public HistoryItem(String id, String title, String url, long timestamp) {
		this.id = id;
		this.title = title;
		this.url = url;
		this.timestamp = timestamp;
	}
	
	public void setId(String id) { this.id = id; }
	public void setId(long id) { this.id = String.valueOf(id); }
	public void setId(int id) { this.id = String.valueOf(id); }
	public String getId() { return id; }
	public String getTitle() { return title; }
	public void setTitle(String title) { this.title = title; }
	public String getUrl() { return url; }
	public void setUrl(String url) { this.url = url; }
	public long getTimestamp() { return timestamp; }
	public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
	public ArrayList<String> getHilist() { return hilist; }
	public void setHilist(ArrayList<String> hilist) { if (hilist != null) this.hilist = hilist; }
	public String getDesc() { return savedDesc; }
	public void setDesc(String savedDesc) {
		if (savedDesc != null && !savedDesc.isEmpty()) {
			hilist.add(savedDesc);
			this.savedDesc = savedDesc;
		}
	}
	public Integer getBint() { return hilist.size(); }
	public void setBint(Integer bint) { this.bint = bint; }
	public String getCurrentDesc() { return currentDesc; }
	public void setCurrentDesc(String currentDesc) { this.currentDesc = currentDesc; }
	@Override public String toString() { return (title != null && !title.isEmpty()) ? title : (url != null ? url : ""); }
	public boolean isValid() { return url != null && !url.isEmpty(); }
	public String getDisplayText() {
		if (title != null && !title.isEmpty() && !title.equals(url)) {
			return title + "\n" + (url != null ? url : "");
		}
		return url != null ? url : "";
	}
	public String getShortUrl() {
		if (url == null) return "";
		if (url.length() > 50) return url.substring(0, 47) + "...";
		return url;
	}
	public void clearHilist() {
		hilist.clear();
		savedDesc = "https://www.yandex.ru/";
		currentDesc = "";
	}
	public boolean hasValidUrl() {
		return url != null && !url.isEmpty() && (url.startsWith("http://") || url.startsWith("https://"));
	}
}