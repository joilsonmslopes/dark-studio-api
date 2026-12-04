package com.darkstudio.integration.narration;

import com.darkstudio.dto.VideoScriptRequest;

import java.io.IOException;
import java.nio.file.Path;

public interface NarrationProvider {
    Path generate(VideoScriptRequest script,  Path directory)
            throws IOException, InterruptedException;
}
