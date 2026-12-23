export interface ResourceServiceBadge {
  label: string;
  chipClass: string;
}

function inferBadgeByExtension(pathOrFilename: string): ResourceServiceBadge | null {
  if (/\.pdf$/i.test(pathOrFilename)) {
    return { label: 'PDF', chipClass: 'chip-coral' };
  }
  if (/\.zip$/i.test(pathOrFilename)) {
    return { label: 'ZIP Archive', chipClass: 'chip-neutral' };
  }
  if (/\.(docx?|pptx?|xlsx?|csv|txt|md|markdown|json)$/i.test(pathOrFilename)) {
    return { label: 'Document', chipClass: 'chip-neutral' };
  }
  if (/\.(png|jpe?g|webp|gif|svg)$/i.test(pathOrFilename)) {
    return { label: 'Image Asset', chipClass: 'chip-success' };
  }
  return null;
}

export function inferResourceServiceBadge(
  rawUrl: string | null | undefined,
  fileName?: string | null,
  isFile?: boolean
): ResourceServiceBadge {
  if (fileName) {
    const extBadge = inferBadgeByExtension(fileName.trim().toLowerCase());
    if (extBadge) return extBadge;
  }
  if (isFile) {
    return { label: 'Private File', chipClass: 'chip-evergreen' };
  }
  if (!rawUrl) {
    return { label: 'Link', chipClass: 'chip-neutral' };
  }

  try {
    const parsed = new URL(rawUrl);
    const host = parsed.hostname.toLowerCase();
    const path = parsed.pathname.toLowerCase();

    if (host === 'github.com' || host.endsWith('.github.com')) {
      return { label: 'GitHub', chipClass: 'chip-evergreen' };
    }
    if (host === 'figma.com' || host.endsWith('.figma.com')) {
      return { label: 'Figma', chipClass: 'chip-marigold' };
    }
    if (host === 'notion.so' || host.endsWith('.notion.so') || host.endsWith('.notion.site')) {
      return { label: 'Notion', chipClass: 'chip-neutral' };
    }
    if (host === 'docs.google.com' || host === 'drive.google.com') {
      return { label: 'Google Drive', chipClass: 'chip-neutral' };
    }
    if (host === 'linear.app' || host.endsWith('.linear.app')) {
      return { label: 'Linear', chipClass: 'chip-neutral' };
    }

    const extBadge = inferBadgeByExtension(path);
    if (extBadge) return extBadge;

    if (host === 'res.cloudinary.com') {
      return path.includes('/raw/')
        ? { label: 'Private File', chipClass: 'chip-neutral' }
        : { label: 'Image Asset', chipClass: 'chip-success' };
    }
  } catch {
    // Fall back to generic badge for unparseable strings
  }
  return { label: 'Link', chipClass: 'chip-neutral' };
}
