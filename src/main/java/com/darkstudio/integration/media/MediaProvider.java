
package com.darkstudio.integration.media;

import com.darkstudio.dto.VideoScriptRequest;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public interface MediaProvider {

    List<Path> downloadScenes(
            VideoScriptRequest script,
            Path directory
    ) throws IOException;

}
