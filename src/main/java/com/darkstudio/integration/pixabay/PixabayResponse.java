
package com.darkstudio.integration.pixabay;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PixabayResponse(

        int total,

        int totalHits,

        List<Image> hits

) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Image(

            Long id,

            @JsonProperty("pageURL")
            String pageUrl,

            @JsonProperty("largeImageURL")
            String largeImageUrl,

            @JsonProperty("webformatURL")
            String webformatUrl,

            @JsonProperty("fullHDURL")
            String fullHdUrl,

            String tags,

            String user,

            int imageWidth,

            int imageHeight

    ) {
    }
}
