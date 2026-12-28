package com.example.cafemanagement.ai;

/**
 * Optional pluggable adapter if an on-device neural runtime (e.g. MediaPipe / llama.cpp)
 * is connected in the future. Default implementation runs 100% locally in Java.
 */
public interface LocalModelAdapter {

    boolean isAvailable();

    String generate(String systemPrompt, String groundedContext, String userPrompt);

    final class NoOp implements LocalModelAdapter {
        @Override
        public boolean isAvailable() {
            return false;
        }

        @Override
        public String generate(String systemPrompt, String groundedContext, String userPrompt) {
            return "";
        }
    }
}
