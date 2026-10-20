# AttachedFile 도메인

## 비즈니스 규칙
- 업로드: `POST /api/attached-file/upload?moduleName=` → `{upload-directory}/{moduleName}/yyyy/MM/dd/{uid}` 경로에 확장자 없이 저장. DB `attached_file.file_path`엔 upload-directory 이하 상대경로.
- 조회: `GET /api/attached-file/{uid}` — 이미지(`image/*`)는 inline, 그 외는 attachment.
- 파일 내용은 uid별로 바뀌지 않음(교체 = 새 uid 업로드) → 이미지 응답에 `Cache-Control: public, max-age=1년, immutable`. 모바일 웹뷰가 매번 재다운로드하던 문제(Spring Security 기본 no-store) 해결용.
- 썸네일: `GET /api/attached-file/{uid}?w=N`
  - N은 `AttachedFileService.THUMBNAIL_WIDTHS`(200/480/960) 중 가장 가까운 값으로 맞춤 — 임의 크기로 디스크가 차는 것 방지.
  - 최초 요청 시 Thumbnailator로 생성해 원본 옆 `{file_path}_w{N}`에 저장, 이후 재사용(기존 이미지도 요청 시점에 자동 생성 — 일괄 변환 불필요).
  - 임시 파일에 쓴 뒤 ATOMIC_MOVE — 동시 요청에도 덜 써진 파일이 나가지 않음.
  - 대상은 JPEG/PNG만. 원본이 이미 N 이하이거나, GIF/SVG/HEIC/CMYK 등 디코딩 실패 시 원본 반환.
  - JPEG → JPEG(품질 0.8), PNG → PNG(투명 유지). EXIF 회전(아이폰 세로 사진) 자동 반영.
- 프론트는 `client/src/utils/fileUrl.ts`의 `fileUrl(raw, THUMB.*)` 또는 템플릿 필터 `| thumb(N)`로 URL을 만듦. 업로드 전 `compressImage`로 긴 변 1920px JPEG로 축소(`api/attachedFile.ts uploadFile` 등).

## 관련 엔티티
- AttachedFile (uid, originalName, fileName, fileSize, fileType, useYn, filePath, createDate)

## 권한 규칙
- `/api/attached-file/**` 전체 permitAll (SecurityConfig, ResourceServerConfig) — 업로드도 비인증 허용 상태.

## 주요 서비스 메서드
| 메서드 | 설명 |
|--------|------|
| save | 파일 저장 + AttachedFile 생성 |
| getResource(file) | 원본 Resource |
| getResource(file, width) | 썸네일 Resource (없으면 생성, 불가하면 원본) |
| changeState | useYn 변경 |

## 미완성 기능 (TODO)
- [ ] 업로드 API가 비인증 허용 — 필요 시 인증/용량 제한 검토
- [ ] 원본 삭제 시 `_w*` 썸네일 정리 로직 없음(현재 파일 삭제 기능 자체가 없음)
