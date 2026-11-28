package com.my.rnbarsic;

import java.io.Serializable;

public class PasswordItem implements Serializable {
    private String id;
    private String siteName;
    private String url;
    private String login;
    private String password;
    private long timestamp;
    private String notes;

    public PasswordItem() {
        this.timestamp = System.currentTimeMillis();
        this.id = String.valueOf(System.currentTimeMillis());
    }

    public PasswordItem(String siteName, String url, String login, String password) {
        this.siteName = siteName;
        this.url = url;
        this.login = login;
        this.password = password;
        this.timestamp = System.currentTimeMillis();
        this.id = String.valueOf(System.currentTimeMillis());
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getSiteName() { return siteName != null && !siteName.isEmpty() ? siteName : getDomainFromUrl(url); }
    public void setSiteName(String siteName) { this.siteName = siteName; }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    public String getLogin() { return login; }
    public void setLogin(String login) { this.login = login; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    private String getDomainFromUrl(String url) {
        if (url == null) return "";
        try {
            android.net.Uri uri = android.net.Uri.parse(url);
            String host = uri.getHost();
            if (host == null) return url;
            host = host.replaceFirst("^www\\.", "");
            return host;
        } catch (Exception e) {
            return url;
        }
    }

    public String getDisplayName() {
        return getSiteName() + " (" + getLogin() + ")";
    }

    @Override
    public String toString() {
        return getDisplayName();
    }

    public boolean isValid() {
        return url != null && !url.isEmpty() && login != null && !login.isEmpty() && password != null && !password.isEmpty();
    }
}