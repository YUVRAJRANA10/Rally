import { useRef, useState, type ChangeEvent } from 'react';
import { Upload } from 'lucide-react';
import type { MediaPurpose } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import {
  WORKSPACE_RESOURCE_ACCEPT,
  type UploadedResourceResult,
  uploadImageToMediaStore,
  uploadWorkspaceResourceToMediaStore,
} from '../utils/mediaUpload';

interface ImageUploadButtonProps {
  purpose: MediaPurpose;
  rallyId?: string | null;
  label?: string;
  onUploaded: (secureUrl: string) => void;
  onError?: (message: string) => void;
  disabled?: boolean;
  compact?: boolean;
}

export function ImageUploadButton({
  purpose,
  rallyId,
  label = 'Upload image',
  onUploaded,
  onError,
  disabled = false,
  compact = true,
}: ImageUploadButtonProps) {
  const { mediaUploadConfigured } = useAuth();
  const inputRef = useRef<HTMLInputElement | null>(null);
  const [isUploading, setIsUploading] = useState(false);

  if (!mediaUploadConfigured) {
    return null;
  }

  const handleFileChange = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;

    setIsUploading(true);
    try {
      const uploaded = await uploadImageToMediaStore(file, purpose, rallyId);
      onUploaded(uploaded.secureUrl);
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Unable to upload image right now.';
      onError?.(message);
    } finally {
      setIsUploading(false);
    }
  };

  return (
    <>
      <input
        ref={inputRef}
        type="file"
        accept="image/jpeg,image/png,image/webp,image/gif"
        onChange={handleFileChange}
        style={{ display: 'none' }}
        aria-label={label}
      />
      <button
        type="button"
        className={compact ? 'btn btn-secondary btn-sm' : 'btn btn-secondary'}
        disabled={disabled || isUploading}
        onClick={() => inputRef.current?.click()}
      >
        <Upload size={14} aria-hidden="true" />
        <span>{isUploading ? 'Uploading...' : label}</span>
      </button>
    </>
  );
}

interface ResourceFileUploadButtonProps {
  rallyId: string;
  label?: string;
  onUploaded?: (secureUrl: string, fileName: string) => void;
  onFileUploaded?: (uploaded: UploadedResourceResult) => void;
  onError?: (message: string) => void;
  disabled?: boolean;
}

export function ResourceFileUploadButton({
  rallyId,
  label = 'Upload File or Image',
  onUploaded,
  onFileUploaded,
  onError,
  disabled = false,
}: ResourceFileUploadButtonProps) {
  const { mediaUploadConfigured } = useAuth();
  const inputRef = useRef<HTMLInputElement | null>(null);
  const [isUploading, setIsUploading] = useState(false);

  if (!mediaUploadConfigured) {
    return null;
  }

  const handleFileChange = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;

    setIsUploading(true);
    try {
      const uploaded = await uploadWorkspaceResourceToMediaStore(file, rallyId);
      onFileUploaded?.(uploaded);
      onUploaded?.(uploaded.secureUrl, uploaded.fileName);
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Unable to upload file right now.';
      onError?.(message);
    } finally {
      setIsUploading(false);
    }
  };

  return (
    <>
      <input
        ref={inputRef}
        type="file"
        accept={WORKSPACE_RESOURCE_ACCEPT}
        onChange={handleFileChange}
        style={{ display: 'none' }}
        aria-label={label}
      />
      <button
        type="button"
        className="btn btn-secondary btn-sm"
        disabled={disabled || isUploading}
        onClick={() => inputRef.current?.click()}
      >
        <Upload size={14} aria-hidden="true" />
        <span>{isUploading ? 'Uploading...' : label}</span>
      </button>
    </>
  );
}
