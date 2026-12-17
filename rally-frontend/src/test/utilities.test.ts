import { beforeEach, describe, expect, it } from 'vitest';
import {
  clearPendingIntent,
  getSafeAuthRedirectTarget,
  isPublicRallyDetailPath,
  readPendingIntentForRally,
  savePendingIntent,
} from '../auth/pendingIntent';
import { getInitials, isValidHttpUrl, normalizeHttpUrl } from '../utils/formatters';

describe('formatters utilities', () => {
  it('computes clean initials for single and multi-word names', () => {
    expect(getInitials('Yuvraj Singh')).toBe('YS');
    expect(getInitials('Alice')).toBe('AL');
    expect(getInitials('  ')).toBe('?');
    expect(getInitials(null)).toBe('?');
  });

  it('validates and normalizes HTTP(S) URLs while rejecting unsafe schemes', () => {
    expect(normalizeHttpUrl('  HTTPS://GitHub.com/YUVRAJRANA10 ')).toBe(
      'https://GitHub.com/YUVRAJRANA10'
    );
    expect(isValidHttpUrl('https://rally.example.com/app')).toBe(true);
    expect(isValidHttpUrl('http://localhost:5173')).toBe(true);
    expect(isValidHttpUrl('javascript:alert(1)')).toBe(false);
    expect(isValidHttpUrl('ftp://example.com')).toBe(false);
    expect(isValidHttpUrl('   ')).toBe(false);
  });
});

describe('pendingIntent and safe redirect utilities', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  it('saves, reads by matching rallyId, and clears apply intents', () => {
    savePendingIntent({
      type: 'apply',
      rallyId: 'rally-123',
      rallyTitle: 'CrossSense',
      openRoleId: 'role-1',
      openRoleTitle: 'Frontend',
      message: 'Happy to contribute',
    });

    expect(readPendingIntentForRally('rally-123')?.openRoleTitle).toBe('Frontend');
    expect(readPendingIntentForRally('other-rally')).toBeNull();

    clearPendingIntent();
    expect(readPendingIntentForRally('rally-123')).toBeNull();
  });

  it('sanitizes redirect destinations and allows only internal non-auth targets', () => {
    expect(getSafeAuthRedirectTarget('/discover?category=STARTUP')).toBe(
      '/discover?category=STARTUP'
    );
    expect(getSafeAuthRedirectTarget('//evil.example.com')).toBe('/my-rallies');
    expect(getSafeAuthRedirectTarget('https://evil.example.com')).toBe('/my-rallies');
    expect(getSafeAuthRedirectTarget('/signin')).toBe('/my-rallies');
    expect(getSafeAuthRedirectTarget('/signup?next=/x')).toBe('/my-rallies');
  });

  it('recognizes public rally detail paths separately from protected rally routes', () => {
    expect(isPublicRallyDetailPath('/rallies/2ca1e7eb-433f-426d-8187-26ca1cdbd149')).toBe(true);
    expect(isPublicRallyDetailPath('/rallies/new')).toBe(false);
    expect(isPublicRallyDetailPath('/rallies/2ca1e7eb/edit')).toBe(false);
    expect(isPublicRallyDetailPath('/rallies/2ca1e7eb/workspace')).toBe(false);
  });
});
