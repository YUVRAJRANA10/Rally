import { requestMediaUploadSignature } from '../api/endpoints';
import type { MediaPurpose } from '../api/types';

const ALLOWED_IMAGE_MIME_TYPES = new Set([
  'image/jpeg',
  'image/jpg',
  'image/png',
  'image/webp',
  'image/gif',
]);

const ALLOWED_FILE_EXTENSIONS = new Set([
  'pdf',
  'txt',
  'md',
  'markdown',
  'csv',
  'json',
  'doc',
  'docx',
  'ppt',
  'pptx',
  'xls',
  'xlsx',
  'zip',
]);

export const WORKSPACE_RESOURCE_ACCEPT =
  'image/jpeg,image/png,image/webp,image/gif,.pdf,.txt,.md,.markdown,.csv,.json,.doc,.docx,.ppt,.pptx,.xls,.xlsx,.zip';

export interface UploadedImageResult {
  secureUrl: string;
  publicId: string;
  resourceType?: string;
  format?: string;
  bytes?: number;
  width?: number;
  height?: number;
}

export interface UploadedResourceResult extends UploadedImageResult {
  fileName: string;
  isImage: boolean;
}

function getFileExtension(fileName: string): string {
  const parts = fileName.trim().toLowerCase().split('.');
  return parts.length > 1 ? parts[parts.length - 1] : '';
}

async function performSignedCloudinaryUpload(
  file: File,
  purpose: MediaPurpose,
  rallyId: string | null | undefined,
  label: string
): Promise<UploadedImageResult> {
  const sig = await requestMediaUploadSignature({ purpose, rallyId: rallyId ?? null });

  if (file.size > sig.maxFileSizeBytes) {
    const maxMb = (sig.maxFileSizeBytes / (1024 * 1024)).toFixed(1).replace(/\.0$/, '');
    throw new Error(`${label} is too large. Maximum allowed size is ${maxMb} MB.`);
  }

  const formData = new FormData();
  formData.append('file', file);
  formData.append('api_key', sig.apiKey);
  formData.append('timestamp', String(sig.timestamp));
  formData.append('signature', sig.signature);
  formData.append('folder', sig.folder);
  if (sig.allowedFormats) {
    formData.append('allowed_formats', sig.allowedFormats);
  }
  if (sig.useFilename) {
    formData.append('use_filename', 'true');
  }
  if (sig.deliveryType) {
    formData.append('type', sig.deliveryType);
  }

  const response = await fetch(sig.uploadUrl, {
    method: 'POST',
    body: formData,
  });

  const data = (await response.json().catch(() => null)) as {
    secure_url?: string;
    public_id?: string;
    resource_type?: string;
    format?: string;
    bytes?: number;
    width?: number;
    height?: number;
    error?: { message?: string };
  } | null;

  if (!response.ok || (!data?.secure_url && !data?.public_id)) {
    throw new Error(data?.error?.message || `${label} upload failed. Please try again.`);
  }

  return {
    secureUrl: data.secure_url ?? '',
    publicId: data.public_id ?? '',
    resourceType: data.resource_type,
    format: data.format,
    bytes: typeof data.bytes === 'number' ? data.bytes : file.size,
    width: data.width,
    height: data.height,
  };
}

export async function uploadImageToMediaStore(
  file: File,
  purpose: MediaPurpose,
  rallyId?: string | null
): Promise<UploadedImageResult> {
  if (!ALLOWED_IMAGE_MIME_TYPES.has(file.type.toLowerCase())) {
    throw new Error('Please choose a JPG, PNG, WebP, or GIF image.');
  }
  return performSignedCloudinaryUpload(file, purpose, rallyId, 'Image');
}

export async function uploadWorkspaceResourceToMediaStore(
  file: File,
  rallyId: string
): Promise<UploadedResourceResult> {
  const isImage = ALLOWED_IMAGE_MIME_TYPES.has(file.type.toLowerCase());
  const ext = getFileExtension(file.name);

  if (!isImage && !ALLOWED_FILE_EXTENSIONS.has(ext)) {
    throw new Error(
      'Unsupported file type. Upload a PDF, Word/Slides/Excel doc, TXT/MD/CSV/JSON, ZIP, or JPG/PNG/WebP/GIF image.'
    );
  }

  const purpose: MediaPurpose = isImage ? 'WORKSPACE_RESOURCE' : 'WORKSPACE_FILE';
  const result = await performSignedCloudinaryUpload(file, purpose, rallyId, isImage ? 'Image' : 'File');
  return {
    ...result,
    fileName: file.name,
    isImage,
  };
}
