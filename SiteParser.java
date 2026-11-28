package com.my.rnbarsic;

import android.content.Context;
import libcore.util.NonNull;

/**
* Интерфейс для парсеров сайтов.
* Каждый парсер должен уметь извлекать прямой URL медиафайла из страницы.
*/
// Исправьте SiteParser.java:
import com.my.rnbarsic.MediaUrlRouter.ResolutionCallback;
import libcore.util.NonNull;

public interface SiteParser {
	void extractMediaUrl(@NonNull String pageUrl, @NonNull Context context,
	@NonNull MediaUrlCallback callback);
	
	void extractWithType(@NonNull String pageUrl, @NonNull Context context,
	@NonNull MediaUrlRouter.ResolutionCallback callback);
}