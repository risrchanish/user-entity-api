package com.syncvault.notification_service.util;

public final class FileUtils {

    private FileUtils(){}

    public static String formatSize(long bytes){
        if(bytes < 1024){
            return bytes + " bytes";
        }
        if(bytes < 1024 * 1024){
            double kb = bytes / 1024.0;
            return Math.round(kb) + " KB";
        }
        double mb = bytes / (1024.0 * 1024.0);
        return String.format("%.1f MB", mb);
    }
}