/**
 * 업로드 전 사진 축소 — 휴대폰 사진(3~7MB)을 긴 변 1920px JPEG로 줄여 모바일 업로드 시간·서버 용량을 아낌.
 * PNG(투명 배경 로고 등)·GIF(움짤)·이미 작은 파일은 그대로 둠. 실패하거나 오히려 커지면 원본 반환.
 * EXIF 회전은 최신 브라우저가 <img>를 캔버스에 그릴 때 자동 반영함(image-orientation: from-image 기본값).
 */
const MAX_EDGE = 1920;
const QUALITY = 0.82;
const SKIP_UNDER_BYTES = 300 * 1024;

const loadImage = (file: File) => new Promise<HTMLImageElement>((resolve, reject) => {
  const url = URL.createObjectURL(file);
  const img = new Image();
  img.onload = () => {
    URL.revokeObjectURL(url);
    resolve(img);
  };
  img.onerror = () => {
    URL.revokeObjectURL(url);
    reject(new Error('image load failed'));
  };
  img.src = url;
});

export async function compressImage(file: File): Promise<File> {
  if (!file || !file.type || !file.type.startsWith('image/')) return file;
  if (file.type === 'image/png' || file.type === 'image/gif' || file.type === 'image/svg+xml') return file;
  if (file.size < SKIP_UNDER_BYTES) return file;

  try {
    const img = await loadImage(file);
    const scale = Math.min(1, MAX_EDGE / Math.max(img.naturalWidth, img.naturalHeight));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(img.naturalWidth * scale);
    canvas.height = Math.round(img.naturalHeight * scale);
    const ctx = canvas.getContext('2d');
    if (!ctx) return file;
    ctx.drawImage(img, 0, 0, canvas.width, canvas.height);

    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', QUALITY));
    if (!blob || blob.size >= file.size) return file;
    const name = file.name.replace(/\.[^.]+$/, '') || 'image';
    return new File([blob], `${name}.jpg`, { type: 'image/jpeg', lastModified: Date.now() });
  } catch (e) {
    return file;
  }
}
