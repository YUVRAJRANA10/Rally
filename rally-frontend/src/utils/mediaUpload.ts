import { requestMediaUploadSignature } from '../api/endpoints';
import type { MediaPurpose } from '../api/types';

const ALLOWED_MIME_TYPES = new Set([
  'image/jpeg',
  'image/jpg',
  'image/png',
  'image/webp',
  'image/gif',
]);

export interface UploadedImageResult {
  secureUrl: string;
  publicId: string;
  width?: number;
  height?: number;
}

export async function uploadImageToMediaStore(
  file: File,
  purpose: MediaPurpose,
  rallyId?: string | null
): Promise<UploadedImageResult> {
  if (!ALLOWED_MIME_TYPES.has(file.type.toLowerCase())) {
    throw new Error('Please choose a JPG, PNG, WebP, or GIF image.');
  }

  const sig = await requestMediaUploadSignature({ purpose, rallyId: rallyId ?? null });

  if (file.size > sig.maxFileSizeBytes) {
    const maxMb = (sig.maxFileSizeBytes / (1024 * 1024)).toFixed(1).replace(/\.0$/, '');
    throw new Error(`Image is too large. Maximum allowed size is ${maxMb} MB.`);
  }

  const formData = new FormData();
  formData.append('file', file);
  formData.append('api_key', sig.apiKey);
  formData.append('timestamp', String(sig.timestamp));
  formData.append('signature', sig.signature);
  formData.append('folder', sig.folder);
  formData.append('allowed_formats', sig.allowedFormats);

  const response = await fetch(sig.uploadUrl, {
    method: 'POST',
    body: formData,
  });

  const data = (await response.json().catch(() => null)) as {
    secure_url?: string;
    public_id?: string;
    width?: number;
    height?: number;
    error?: { message?: string };
  } | null;

  if (!response.ok || !data?.secure_url) {
    throw new Error(data?.error?.message || 'Image upload failed. Please try again.');
  }

  return {
    secureUrl: data.secure_url,
    publicId: data.public_id ?? '',
    width: data.width,
    height: data.height,
  };
}
