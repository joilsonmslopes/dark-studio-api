
package com.darkstudio.controller;

import com.darkstudio.dto.VideoScriptRequest;
import com.darkstudio.model.VideoJob;
import com.darkstudio.service.VideoService;

import jakarta.validation.Valid;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.nio.file.Path;
import java.util.UUID;

@RestController
@RequestMapping("/api/videos")
public class VideoController {

    private final VideoService videoService;

    public VideoController(VideoService videoService) {
        this.videoService = videoService;
    }

    @PostMapping
    public ResponseEntity<VideoJob> generate(@Valid @RequestBody VideoScriptRequest script) {

        VideoJob job = videoService.generate(script);

        return ResponseEntity
                .accepted()
                .location(
                        URI.create(
                                "/api/videos/" + job.id()
                        )
                )
                .body(job);
    }

    @GetMapping("/{id}")
    public ResponseEntity<VideoJob> findById(@PathVariable UUID id) {

        return ResponseEntity.ok(
                videoService.findById(id)
        );
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> download(@PathVariable UUID id) {

        Path file = videoService.getVideoFile(id);

        Resource resource = new FileSystemResource(
                file
        );

        String disposition = ContentDisposition
                .attachment()
                .filename(id + ".mp4")
                .build()
                .toString();

        return ResponseEntity.ok()
                .contentType(
                        MediaType.parseMediaType("video/mp4")
                )
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        disposition
                )
                .body(resource);
    }


    @PostMapping("/{id}/render")
    public ResponseEntity<VideoJob> reprocess(@PathVariable UUID id) {

        VideoJob job = videoService.reprocess(id);

        return ResponseEntity
                .accepted()
                .location(
                        URI.create(
                                "/api/videos/" + job.id()
                        )
                )
                .body(job);
    }

}
