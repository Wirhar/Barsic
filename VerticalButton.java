package com.my.rnbarsic;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.widget.Button;
import android.graphics.Paint;

public class VerticalButton extends Button {

    public VerticalButton(Context context) {
        super(context);
        init();
    }

    public VerticalButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public VerticalButton(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        init();
    }

    private void init() {
        setPadding(1, 1, 1, 1);
        setMinWidth(1);
        setMinHeight(1);
        setBackground(null);
        setIncludeFontPadding(false);
        setSingleLine(true);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        String text = getText().toString();
        float textWidth = getPaint().measureText(text);
        float textHeight = getPaint().getTextSize();
        
        int width = (int) (textHeight + 4);
        int height = (int) (textWidth + 4);
        
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        String text = getText().toString();
        int color = getCurrentTextColor();
        
        canvas.save();
        
        float centerX = getWidth() / 2f;
        float centerY = getHeight() / 2f;
        
        // Поворачиваем для чтения снизу вверх
        canvas.translate(centerX, centerY);
        canvas.rotate(-90);
        
        // Устанавливаем цвет текста
        getPaint().setColor(color);
        getPaint().setTextAlign(Paint.Align.CENTER);
        
        // Рисуем текст
        float y = (getPaint().descent() + getPaint().ascent()) / 2f;
        canvas.drawText(text, 0, -y, getPaint());
        
        canvas.restore();
    }
}