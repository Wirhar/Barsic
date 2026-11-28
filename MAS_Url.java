package com.my.rnbarsic;

public class MAS_Url {
	private final String url;
	private String title;
	private String description;
	
	public MAS_Url(String url) { this.url = url; this.title = ""; this.description = ""; }
	public MAS_Url(String url, String title) { this.url = url; this.title = title; this.description = ""; }
	public MAS_Url(String url, String title, String description) { this.url = url; this.title = title; this.description = description; }
	public String getUrl() { return url; }
	public String getTitle() { return (title != null && !title.isEmpty()) ? title : url; }
	public void setTitle(String title) { this.title = title; }
	public String getDescription() { return description; }
	public void setDescription(String description) { this.description = description; }
	@Override public String toString() { return getTitle(); }
}