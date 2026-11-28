package com.my.rnbarsic;

import android.webkit.MimeTypeMap;

public class FileTypeHelper {

  public enum FileCategory {
    IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE, OTHER
  }

  public static FileCategory getCategoryByMimeType(String mimeType) {
    if (mimeType == null)
      return FileCategory.OTHER;
    if (mimeType.startsWith("image/"))
      return FileCategory.IMAGE;
    if (mimeType.startsWith("video/"))
      return FileCategory.VIDEO;
    if (mimeType.startsWith("audio/"))
      return FileCategory.AUDIO;
    if (mimeType.equals("application/pdf") || mimeType.equals("application/msword")
        || mimeType
            .equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        || mimeType.equals("application/vnd.ms-excel")
        || mimeType.equals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) {
      return FileCategory.DOCUMENT;
    }
    if (mimeType.equals("application/zip") || mimeType.equals("application/x-rar-compressed")
        || mimeType.equals("application/x-7z-compressed")) {
      return FileCategory.ARCHIVE;
    }
    return FileCategory.OTHER;
  }

  public static String getSaveDirectoryName(FileCategory category) {
    switch (category) {
      case IMAGE:
        return "Images";
      case VIDEO:
        return "Videos";
      case AUDIO:
        return "Audio";
      case DOCUMENT:
        return "Documents";
      case ARCHIVE:
        return "Archives";
      case OTHER:
      default:
        return "Downloads";
    }
  }

  public static FileCategory getCategoryByFileName(String fileName) {
    if (fileName == null)
      return FileCategory.OTHER;
    String ext = MimeTypeMap.getFileExtensionFromUrl(fileName);
    if (ext == null)
      return FileCategory.OTHER;
    String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
    return getCategoryByMimeType(mime);
  }

}