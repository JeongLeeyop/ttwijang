package com.ttwijang.cms.api.attached_file.controller;

import java.util.concurrent.TimeUnit;

import javax.servlet.http.HttpServletRequest;

import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.ttwijang.cms.api.attached_file.dto.AttachedFileDto;
import com.ttwijang.cms.api.attached_file.dto.mapper.AttachedFileMapper;
import com.ttwijang.cms.api.attached_file.exception.AttachedFileNotFoundException;
import com.ttwijang.cms.api.attached_file.service.AttachedFileService;
import com.ttwijang.cms.entity.AttachedFile;
import com.ttwijang.cms.util.FileNameUtil;

import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/api/attached-file")
@AllArgsConstructor
public class AttachedFileController {
	
	private final AttachedFileService attachedFileService;
	
	@PostMapping("/upload")
	public ResponseEntity<AttachedFileDto.detail> upload(
			@RequestParam("file") MultipartFile file,
			@RequestParam(value = "moduleName", required = false, defaultValue = "post") String moduleName) {
		return ResponseEntity.ok(AttachedFileMapper.INSTANCE.entityToDetailDto(attachedFileService.save(file, moduleName)));
	}

	@GetMapping("{fileUid}/info")
	public ResponseEntity<AttachedFile> get(@PathVariable("fileUid") AttachedFile attachedFile) {
		if(attachedFile == null) throw new AttachedFileNotFoundException("파일을 찾을 수 없습니다.");
		return ResponseEntity.ok(attachedFile);
	}
	
	/**
	 * w(가로 px)를 주면 썸네일 — 200/480/960 중 가까운 값. 목록·로고는 작은 값으로 요청.
	 * 파일은 uid별로 내용이 바뀌지 않으므로 이미지는 1년 캐시(모바일 웹뷰에서 매번 재다운로드 방지).
	 */
	@GetMapping("{fileUid}")
	public ResponseEntity<Resource> fileDownload(@PathVariable("fileUid") AttachedFile attachedFile,
			@RequestParam(value = "w", required = false) Integer width,
			HttpServletRequest request) {
		if(attachedFile == null) throw new AttachedFileNotFoundException("파일을 찾을 수 없습니다.");
		Resource fileResource = attachedFileService.getResource(attachedFile, width);
		String filename = FileNameUtil.resolveFilename(request.getHeader("User-Agent"), attachedFile.getOriginalName());
		
		HttpHeaders headers = new HttpHeaders();
		String contentType = attachedFile.getFileType();
		// 이미지 파일은 인라인으로 표시, 나머지는 다운로드
		if (contentType != null && contentType.startsWith("image/")) {
			headers.add(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"");
		} else {
			headers.add(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"");
		}
		headers.add(HttpHeaders.CONTENT_TYPE, contentType);
		if (contentType != null && contentType.startsWith("image/")) {
			headers.setCacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().getHeaderValue() + ", immutable");
		}
		return ResponseEntity.ok().headers(headers).body(fileResource);
	}
}
