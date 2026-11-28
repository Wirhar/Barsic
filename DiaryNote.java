package com.my.rnbarsic;

import java.io.File;
import java.io.Serializable;
import java.io.IOException;

public class DiaryNote implements Serializable {
  private static final long serialVersionUID = 1L;

  private String fileName;
  private String title;
  private String content;
  private String key;
  private long createdAt;
  private long updatedAt;

  public DiaryNote() {
    this.createdAt = System.currentTimeMillis();
    this.updatedAt = System.currentTimeMillis();
  }

  public DiaryNote(String fileName, String title, String content, String key) {
    this();
    this.fileName = fileName;
    this.title = title;
    this.content = content;
    this.key = key;
  }

  public void updateFromFile(File file) throws IOException {
    this.fileName = file.getName();
    // Читаем содержимое файла для обновления content
    try {
      StringBuilder content = new StringBuilder();
      java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.FileReader(file));
      String line;
      while ((line = reader.readLine()) != null) {
        content.append(line).append("\n");
      }
      reader.close();
      this.content = content.toString();
    } catch (IOException e) {
      // Игнорируем ошибки чтения
    }
  }

  public String getFileName() {
    return fileName;
  }

  public void setFileName(String fileName) {
    this.fileName = fileName;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getContent() {
    return content;
  }

  public void setContent(String content) {
    this.content = content;
  }

  public String getKey() {
    return key;
  }

  public void setKey(String key) {
    this.key = key;
  }

  public long getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(long createdAt) {
    this.createdAt = createdAt;
  }

  public long getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(long updatedAt) {
    this.updatedAt = updatedAt;
  }
}