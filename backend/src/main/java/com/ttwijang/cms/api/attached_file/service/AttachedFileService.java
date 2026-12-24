	package com.ttwijang.cms.api.attached_file.service;

	import java.io.IOException;
	import java.io.OutputStream;
	import java.util.Iterator;
	import java.net.MalformedURLException;
	import java.nio.file.Files;
	import java.nio.file.Path;
	import java.nio.file.Paths;
	import java.nio.file.StandardCopyOption;
	import java.time.LocalDate;
	import java.time.format.DateTimeFormatter;
	import java.util.UUID;

	import javax.imageio.ImageIO;
	import javax.imageio.ImageReader;
	import javax.imageio.stream.ImageInputStream;
	import javax.transaction.Transactional;

	import com.ttwijang.cms.api.attached_file.AttachedFileProperties;
	import com.ttwijang.cms.api.attached_file.exception.AttachedFileException;
	import com.ttwijang.cms.api.attached_file.exception.AttachedFileNotFoundException;
	import com.ttwijang.cms.api.attached_file.repository.AttachedFileRepository;
	import com.ttwijang.cms.entity.AttachedFile;

	import org.springframework.beans.factory.annotation.Autowired;
	import org.springframework.core.io.Resource;
	import org.springframework.core.io.UrlResource;
	import org.springframework.stereotype.Service;
	import org.springframework.util.StringUtils;
	import org.springframework.web.multipart.MultipartFile;

	import net.coobird.thumbnailator.Thumbnails;

	public interface AttachedFileService {

		AttachedFile save(MultipartFile file, String moduleName);

		void changeState(String fileUid, boolean useState);

		void changeState(String[] fileUidList, boolean useState);

		Resource getResource(AttachedFile attachedFile);

		/**
		 * 가로 width(px)로 줄인 썸네일. 최초 요청 시 원본 옆에 {filePath}_w{width}로 만들어 두고 재사용.
		 * width는 THUMBNAIL_WIDTHS 중 가장 가까운 값으로 맞춤(임의 크기로 디스크가 차는 것 방지).
		 * JPEG/PNG가 아니거나, 원본이 이미 작거나, 읽을 수 없는 이미지면 원본을 그대로 반환.
		 */
		Resource getResource(AttachedFile attachedFile, Integer width);

		int[] THUMBNAIL_WIDTHS = {200, 480, 960};
	}

	@Service
	class AttachedFileServiceImpl implements AttachedFileService {

		private final String uploadRoot;

		private final AttachedFileRepository attachedFileRepository;

		@Autowired
		public AttachedFileServiceImpl(AttachedFileProperties attachedFileProperties,
				AttachedFileRepository attachedFileRepository) {
			this.uploadRoot = attachedFileProperties.getUploadDirectory();
			this.attachedFileRepository = attachedFileRepository;
		}

		@Transactional
		@Override
		public AttachedFile save(MultipartFile file, String moduleName) {
			// 모든 업로드 경로(/attached-file, /team, /review 등)에서 로그인 필수(2026-12-04) — 예전엔 비로그인으로도 올릴 수 있었다
			org.springframework.security.core.Authentication auth =
					org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
			if (auth == null || !auth.isAuthenticated()
					|| auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken) {
				throw new org.springframework.security.access.AccessDeniedException("로그인이 필요합니다.");
			}
			String fileName = StringUtils.cleanPath(file.getOriginalFilename());

			try {
				// 파일 이름 체크
				if (fileName.contains("..")) {
					throw new AttachedFileException("파일명에 부적합한 문자가 있습니다: " + fileName);
				}
				// moduleName은 저장 경로에 그대로 들어가므로 영문·숫자·-·_만 허용(2026-12-04) — 예전엔 "../.."로
				// 업로드 폴더 밖 아무 경로에나 파일을 쓸 수 있었다
				if (moduleName == null || !moduleName.matches("[A-Za-z0-9_-]{1,50}")) {
					throw new AttachedFileException("잘못된 모듈명입니다: " + moduleName);
				}

				String fileUid = UUID.randomUUID().toString();
				String dateDirectory = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));

				// 업로드 디렉토리가 없을 경우 생성
				Path targetDirectory = Paths.get(this.uploadRoot, moduleName, dateDirectory, fileUid);
				if (!Files.exists(targetDirectory)){
					Files.createDirectories(targetDirectory);
				}

				Files.copy(file.getInputStream(), targetDirectory, StandardCopyOption.REPLACE_EXISTING);

				StringBuilder filePathBuilder = new StringBuilder();
				filePathBuilder.append(moduleName).append("/").append(dateDirectory).append("/").append(fileUid);
				AttachedFile attachedFile = new AttachedFile(fileUid, file, filePathBuilder.toString());
				return attachedFileRepository.save(attachedFile);
			} catch (IOException ex) {
				ex.printStackTrace();
				throw new AttachedFileException("파일을 저장 하는데 실패했습니다: " + fileName, ex);
			}
		}

		@Transactional
		@Override
		public void changeState(String fileUid, boolean useState) {
			attachedFileRepository.findById(fileUid).ifPresent(file -> file.setUseYn(useState == true ? 'Y' : 'N'));
		}

		@Override
		public void changeState(String[] fileUidList, boolean useState) {
			for (String fileUid : fileUidList)
				changeState(fileUid, useState);
		}

		@Override
		public Resource getResource(AttachedFile attachedFile, Integer width) {
			String fileType = attachedFile.getFileType();
			boolean jpeg = "image/jpeg".equals(fileType) || "image/jpg".equals(fileType);
			boolean png = "image/png".equals(fileType);
			if (width == null || (!jpeg && !png)) return getResource(attachedFile);

			int targetWidth = nearestThumbnailWidth(width);
			Path original = Paths.get(uploadRoot, attachedFile.getFilePath());
			Path thumbnail = Paths.get(uploadRoot, attachedFile.getFilePath() + "_w" + targetWidth);
			try {
				if (!Files.exists(thumbnail)) {
					int[] size = imageSize(original);
					if (size == null || Math.max(size[0], size[1]) <= targetWidth) return getResource(attachedFile);

					// 동시 요청 시 덜 써진 파일이 나가지 않도록 임시 파일에 쓰고 옮김
					Path temp = Paths.get(thumbnail + "." + UUID.randomUUID() + ".tmp");
					try {
						// size()는 비율 유지, EXIF 회전(아이폰 세로 사진)은 Thumbnailator가 반영
						// toFile()은 확장자를 붙여버리므로 스트림으로 씀
						try (OutputStream out = Files.newOutputStream(temp)) {
							Thumbnails.of(original.toFile())
									.size(targetWidth, targetWidth * 3)
									.outputFormat(jpeg ? "jpg" : "png")
									.outputQuality(jpeg ? 0.8 : 1.0)
									.toOutputStream(out);
						}
						Files.move(temp, thumbnail, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
					} finally {
						Files.deleteIfExists(temp);
					}
				}
				return new UrlResource(thumbnail.toUri());
			} catch (IOException | RuntimeException e) {
				// CMYK JPEG 등 디코딩 실패 — 썸네일 없이 원본으로
				return getResource(attachedFile);
			}
		}

		private int nearestThumbnailWidth(int width) {
			int nearest = THUMBNAIL_WIDTHS[0];
			for (int w : THUMBNAIL_WIDTHS) {
				if (Math.abs(w - width) < Math.abs(nearest - width)) nearest = w;
			}
			return nearest;
		}

		/** 픽셀 디코딩 없이 헤더만 읽어 {가로, 세로}. 읽을 수 없으면 null. */
		private int[] imageSize(Path path) throws IOException {
			try (ImageInputStream in = ImageIO.createImageInputStream(path.toFile())) {
				if (in == null) return null;
				Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
				if (!readers.hasNext()) return null;
				ImageReader reader = readers.next();
				try {
					reader.setInput(in);
					return new int[] {reader.getWidth(0), reader.getHeight(0)};
				} finally {
					reader.dispose();
				}
			}
		}

		@Override
		public Resource getResource(AttachedFile attachedFile) {
			try {
				Path path = Paths.get(uploadRoot, attachedFile.getFilePath());
				Resource resource = new UrlResource(path.toUri());
				if (resource.exists() || resource.isReadable()) {
					return resource;
				} else {
					throw new AttachedFileNotFoundException("파일을 불러 올 수 없습니다.: " + attachedFile.getUid());
				}
			} catch (MalformedURLException e) {
				throw new AttachedFileNotFoundException("파일을 불러 올 수 없습니다.: " + attachedFile.getUid(), e);
			}
		}

	}
