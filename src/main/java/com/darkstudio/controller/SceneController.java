package com.darkstudio.controller;

import com.darkstudio.integration.pixabay.PixabayMediaProvider.Candidate;
import com.darkstudio.model.VideoJob;
import com.darkstudio.service.SceneRevisionService;
import com.darkstudio.service.SceneRevisionService.SceneView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/videos/{id}/scenes")
public class SceneController {
    private final SceneRevisionService revisions;

    public SceneController(SceneRevisionService revisions) {
        this.revisions = revisions;
    }

    @GetMapping
    public ResponseEntity<List<SceneView>> list(@PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(revisions.scenes(id));
    }

    @GetMapping("/{number}/image")
    public ResponseEntity<FileSystemResource> image(@PathVariable UUID id, @PathVariable int number) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG)
                .body(new FileSystemResource(revisions.image(id, number)));
    }

    public record Search(@NotBlank @Size(max = 100) String query) {}

    @PostMapping(value = "/{number}/alternatives", consumes = MediaType.APPLICATION_JSON_VALUE)
    public List<Candidate> search(@PathVariable UUID id, @PathVariable int number,
                                  @RequestBody @Valid Search request) {
        return revisions.search(id, number, request.query());
    }

    @PostMapping(value = "/{number}/revisions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            headers = "X-Dark-Studio=revision")
    public ResponseEntity<VideoJob> revise(@PathVariable UUID id, @PathVariable int number,
                                          @RequestParam(required = false) MultipartFile file,
                                          @RequestParam(required = false) String query,
                                          @RequestParam(required = false) Long imageId,
                                          @RequestParam(required = false) String author) {
        var job = revisions.revise(id, number, file, query, imageId, author);
        return ResponseEntity.accepted().location(URI.create("/api/videos/" + job.id())).body(job);
    }
}
