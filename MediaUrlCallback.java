package com.my.rnbarsic;

import android.content.Context;
import libcore.util.NonNull;
import libcore.util.Nullable;

/**
* Интерфейс для парсеров сайтов.
* Каждый парсер должен уметь извлекать прямой URL медиафайла из страницы.
*/
public interface MediaUrlCallback {
	void onResult(@ Nullable String directUrl);
}