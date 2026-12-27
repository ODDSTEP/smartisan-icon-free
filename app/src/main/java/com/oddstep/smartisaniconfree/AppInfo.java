package com.oddstep.smartisaniconfree;

import android.graphics.drawable.Drawable;

public class AppInfo {
    public final String label;
    public final String packageName;
    public final Drawable defaultIcon;

    public AppInfo(String label, String packageName, Drawable defaultIcon) {
        this.label = label;
        this.packageName = packageName;
        this.defaultIcon = defaultIcon;
    }

    public String iconUrl() {
        return IconRepository.ICON_BASE_URL + packageName + ".png";
    }
}
