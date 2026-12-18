package vn.hrmpig.asset.internal.controller;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.asset.internal.dto.AssetAssignRequest;
import vn.hrmpig.asset.internal.dto.AssetEventResponse;
import vn.hrmpig.asset.internal.dto.AssetQuery;
import vn.hrmpig.asset.internal.dto.AssetRequest;
import vn.hrmpig.asset.internal.dto.AssetResponse;
import vn.hrmpig.asset.internal.dto.AssetReturnRequest;
import vn.hrmpig.asset.internal.dto.AssetStatusRequest;
import vn.hrmpig.asset.internal.dto.AssetTypeRequest;
import vn.hrmpig.asset.internal.dto.AssetTypeResponse;
import vn.hrmpig.asset.internal.service.AssetPhotoService;
import vn.hrmpig.asset.internal.service.AssetQueryService;
import vn.hrmpig.asset.internal.service.AssetService;
import vn.hrmpig.asset.internal.service.AssetTypeService;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.shared.PageResponse;

/** REST endpoints for asset types and assets (US-37, US-39). */
@RestController
@RequestMapping("/api/v1")
class AssetController {

  private final AssetTypeService typeService;
  private final AssetService assetService;
  private final AssetQueryService queryService;
  private final AssetPhotoService photoService;

  AssetController(
      AssetTypeService typeService,
      AssetService assetService,
      AssetQueryService queryService,
      AssetPhotoService photoService) {
    this.typeService = typeService;
    this.assetService = assetService;
    this.queryService = queryService;
    this.photoService = photoService;
  }

  @GetMapping("/asset-types")
  List<AssetTypeResponse> listTypes(
      @RequestParam UUID companyId, @RequestParam(defaultValue = "false") boolean includeInactive) {
    return typeService.list(companyId, includeInactive);
  }

  @PostMapping("/asset-types")
  @ResponseStatus(HttpStatus.CREATED)
  AssetTypeResponse createType(
      @RequestParam UUID companyId, @Valid @RequestBody AssetTypeRequest request) {
    return typeService.create(companyId, request);
  }

  @PutMapping("/asset-types/{id}")
  AssetTypeResponse updateType(
      @PathVariable UUID id, @Valid @RequestBody AssetTypeRequest request) {
    return typeService.update(id, request);
  }

  @GetMapping("/assets")
  PageResponse<AssetResponse> list(@RequestParam UUID companyId, AssetQuery query) {
    return queryService.list(
        companyId, query.filter(), query.pageOrDefault(), query.sizeOrDefault());
  }

  @PostMapping("/assets")
  @ResponseStatus(HttpStatus.CREATED)
  AssetResponse create(@RequestParam UUID companyId, @Valid @RequestBody AssetRequest request) {
    return assetService.create(companyId, request);
  }

  @GetMapping("/assets/mine")
  List<AssetResponse> mine() {
    return queryService.mine();
  }

  @GetMapping("/assets/{id}")
  AssetResponse get(@PathVariable UUID id) {
    return queryService.get(id);
  }

  @PutMapping("/assets/{id}")
  AssetResponse update(@PathVariable UUID id, @Valid @RequestBody AssetRequest request) {
    return assetService.update(id, request);
  }

  @PostMapping("/assets/{id}/assignment")
  AssetResponse assign(@PathVariable UUID id, @Valid @RequestBody AssetAssignRequest request) {
    return assetService.assign(id, request);
  }

  @PostMapping("/assets/{id}/return")
  AssetResponse takeBack(@PathVariable UUID id, @Valid @RequestBody AssetReturnRequest request) {
    return assetService.takeBack(id, request);
  }

  @PostMapping("/assets/{id}/status")
  AssetResponse changeStatus(
      @PathVariable UUID id, @Valid @RequestBody AssetStatusRequest request) {
    return assetService.changeStatus(id, request);
  }

  @GetMapping("/assets/{id}/events")
  List<AssetEventResponse> history(@PathVariable UUID id) {
    return queryService.history(id);
  }

  @PostMapping(value = "/assets/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  AssetResponse uploadPhoto(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
    return photoService.uploadPhoto(id, file);
  }

  @GetMapping("/assets/{id}/photo")
  ResponseEntity<byte[]> photo(@PathVariable UUID id) {
    AttachmentFacade.AttachmentContent content = photoService.photo(id);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(content.contentType()))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline()
                .filename(content.filename(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(content.bytes());
  }
}
