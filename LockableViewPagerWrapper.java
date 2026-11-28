package com.my.rnbarsic;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

public class LockableViewPagerWrapper extends FrameLayout {

    private ViewPager2 viewPager;
    private boolean isSwipeLocked = false;
    private float startX = 0;
    private float startY = 0;
    private boolean isBlockedSwipe = false;

    public LockableViewPagerWrapper(Context context) {
        super(context);
        init(context);
    }

    public LockableViewPagerWrapper(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        viewPager = new ViewPager2(context);
        addView(viewPager, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (isSwipeLocked) {
            switch (ev.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startX = ev.getX();
                    startY = ev.getY();
                    isBlockedSwipe = false;
                    return false;
                    
                case MotionEvent.ACTION_MOVE:
                    float deltaX = ev.getX() - startX;
                    float deltaY = ev.getY() - startY;
                    
                    if (Math.abs(deltaX) > Math.abs(deltaY) && Math.abs(deltaX) > 20) {
                        int currentPos = viewPager.getCurrentItem();
                        // Порядок: 0-Календарь, 1-Электродвигателя, 2-Калькулятор, 3-Меню
                        
                        // Блокируем только свайп на Меню действий (позиция 3)
                        // Блокируем свайп влево с позиции 2 (Калькулятор) на позицию 3 (Меню)
                        if (currentPos == 2 && deltaX < 0) {
                            isBlockedSwipe = true;
                            return true;
                        }
                        // Блокируем свайп вправо с позиции 3 (Меню) на позицию 2 (Калькулятор)
                        if (currentPos == 3 && deltaX > 0) {
                            isBlockedSwipe = true;
                            return true;
                        }
                        // Свайп между Календарем (0) и Электродвигателем (1) НЕ БЛОКИРУЕТСЯ
                        // Свайп между Электродвигателем (1) и Калькулятором (2) НЕ БЛОКИРУЕТСЯ
                    }
                    break;
                    
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (isBlockedSwipe) {
                        isBlockedSwipe = false;
                        return true;
                    }
                    break;
            }
        }
        return super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (isBlockedSwipe) {
            return true;
        }
        return super.onTouchEvent(ev);
    }

    public void setAdapter(FragmentStateAdapter adapter) {
        viewPager.setAdapter(adapter);
    }

    public void setUserInputEnabled(boolean enabled) {
        viewPager.setUserInputEnabled(enabled);
    }

    public void setCurrentItem(int item, boolean smoothScroll) {
        viewPager.setCurrentItem(item, smoothScroll);
    }

    public void setCurrentItem(int item) {
        viewPager.setCurrentItem(item);
    }

    public int getCurrentItem() {
        return viewPager.getCurrentItem();
    }

    public boolean post(@NonNull Runnable action) {
        return viewPager.post(action);
    }

    public void registerOnPageChangeCallback(ViewPager2.OnPageChangeCallback callback) {
        viewPager.registerOnPageChangeCallback(callback);
    }

    public void setSwipeLocked(boolean locked) {
        this.isSwipeLocked = locked;
        if (!locked) {
            isBlockedSwipe = false;
        }
    }

    public ViewPager2 getViewPager() {
        return viewPager;
    }
}