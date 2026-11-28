package com.tm.calemicrime.api.helper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LogHelper {

    private static final Logger LOGGER = LoggerFactory.getLogger("CalemiCrime");

    private LogHelper() {
    }

    public static void log(String source, Object message) {
        LOGGER.info("[{}] {}", source, message);
    }
}
