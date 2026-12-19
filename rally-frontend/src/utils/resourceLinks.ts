export interface ResourceServiceBadge {
  label: string;
  chipClass: string;
}

export function inferResourceServiceBadge(rawUrl: string): ResourceServiceBadge {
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

    if (/\.pdf$/i.test(path)) {
      return { label: 'PDF', chipClass: 'chip-coral' };
    }
    if (/\.zip$/i.test(path)) {
      return { label: 'ZIP Archive', chipClass: 'chip-neutral' };
    }
    if (/\.(docx?|pptx?|xlsx?|csv|txt|md|markdown|json)$/i.test(path)) {
      return { label: 'Document', chipClass: 'chip-neutral' };
    }
    if (/\.(png|jpe?g|webp|gif|svg)$/i.test(path)) {
      return { label: 'Image Asset', chipClass: 'chip-success' };
    }
    if (host === 'res.cloudinary.com') {
      return path.includes('/raw/upload/')
        ? { label: 'Uploaded File', chipClass: 'chip-neutral' }
        : { label: 'Image Asset', chipClass: 'chip-success' };
    }
  } catch {
    // Fall back to generic badge for unparseable strings
  }
  return { label: 'Link', chipClass: 'chip-neutral' };
}
