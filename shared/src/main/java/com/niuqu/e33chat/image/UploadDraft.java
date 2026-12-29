package com.niuqu.e33chat.image;

/** Keep a completed upload separate from any unrelated local tag typed in the meantime. */
public final class UploadDraft {
    private UploadDraft() {}
    public static final int LIMIT = 256;

    /** Null leaves the current draft untouched instead of truncating a tag. */
    public static String append(String current, String value) {
        String result = current.isEmpty() ? value : current + " " + value;
        return result.length() <= LIMIT ? result : null;
    }
}
