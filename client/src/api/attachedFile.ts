import commonRequest from '@/utils/commonRequest';
import { compressImage } from '@/utils/compressImage';

const PATH = '/attached-file';

// 사진은 업로드 전에 축소(compressImage) — 모바일 데이터로 수 MB 원본을 올리지 않도록
export const uploadFile = async (moduleName: string, formData: FormData) => {
  const file = formData.get('file');
  if (file instanceof File) formData.set('file', await compressImage(file));
  return commonRequest({
    url: `${moduleName}/upload`,
    method: 'post',
    data: formData,
    timeout: 0,
  });
};

export const getFile = (fileUid: string) => commonRequest({
  url: `${PATH}/${fileUid}/info`,
  method: 'get',
});

export const downloadFile = (fileUid: string) => commonRequest({
  url: `${PATH}/${fileUid}`,
  method: 'get',
});
