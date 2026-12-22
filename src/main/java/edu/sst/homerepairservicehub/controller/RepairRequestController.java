package edu.sst.homerepairservicehub.controller;

import edu.sst.homerepairservicehub.dto.RepairRequestCreateRequest;
import edu.sst.homerepairservicehub.dto.RepairRequestPatchRequest;
import edu.sst.homerepairservicehub.dto.RepairRequestReplaceRequest;
import edu.sst.homerepairservicehub.dto.RepairRequestResponse;
import edu.sst.homerepairservicehub.exception.ApiException;
import edu.sst.homerepairservicehub.service.RepairRequestService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/listings")
public class RepairRequestController {
    private final RepairRequestService service;
    private final Path uploadDirectory;
    private final String publicBaseUrl;

    public RepairRequestController(
            RepairRequestService service,
            @Value("${app.upload-directory}") String uploadDirectory,
            @Value("${app.public-base-url}") String publicBaseUrl
    ) {
        this.service = service;
        this.uploadDirectory = Path.of(uploadDirectory).toAbsolutePath().normalize();
        this.publicBaseUrl = publicBaseUrl;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RepairRequestResponse create(@Valid @RequestBody RepairRequestCreateRequest request) {
        return service.create(request);
    }

    @GetMapping
    public List<RepairRequestResponse> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public RepairRequestResponse findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @PutMapping("/{id}")
    public RepairRequestResponse replace(@PathVariable Long id, @Valid @RequestBody RepairRequestReplaceRequest request) {
        return service.replace(id, request);
    }

    @PatchMapping("/{id}")
    public RepairRequestResponse patch(@PathVariable Long id, @Valid @RequestBody RepairRequestPatchRequest request) {
        return service.patch(id, request);
    }

    @GetMapping("/search")
    public List<RepairRequestResponse> searchByTag(@RequestParam String tag) {
        return service.searchByTag(tag);
    }

    @GetMapping("/by-owner/{ownerId}")
    public List<RepairRequestResponse> findByOwnerId(@PathVariable Long ownerId) {
        return service.findByOwnerId(ownerId);
    }

    @GetMapping("/open")
    public List<RepairRequestResponse> searchOpen(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String area
    ) {
        return service.searchOpen(category, area);
    }

    @PostMapping("/{id}/cancel")
    public RepairRequestResponse cancel(@PathVariable Long id) {
        return service.cancel(id);
    }

    @PostMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RepairRequestResponse uploadPhoto(@PathVariable Long id, @RequestParam("file") MultipartFile file) throws IOException {
        service.validatePhotoUpload(id);
        String extension = extensionFor(file.getContentType());
        if (file.isEmpty() || extension == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Upload a non-empty JPEG, PNG, or WebP image");
        }
        Files.createDirectories(uploadDirectory);
        String filename = UUID.randomUUID() + extension;
        Path destination = uploadDirectory.resolve(filename).normalize();
        if (!destination.getParent().equals(uploadDirectory)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid upload path");
        }
        Files.copy(file.getInputStream(), destination, StandardCopyOption.REPLACE_EXISTING);
        return service.setPhotoUrl(id, publicBaseUrl + "/uploads/" + filename);
    }

    private String extensionFor(String contentType) {
        if (!StringUtils.hasText(contentType)) return null;
        return switch (contentType.toLowerCase()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> null;
        };
    }
}
