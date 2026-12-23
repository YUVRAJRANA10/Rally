import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, ExternalLink } from 'lucide-react';
import { Link, useNavigate, useParams } from 'react-router';
import { ApiError } from '../api/client';
import { fetchPublicProfile, fetchPublicProfileByUsername } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { GitHubIcon, LinkedInIcon } from '../components/BrandIcons';
import { SkillChip } from '../components/Chips';
import { ErrorBanner } from '../components/Feedback';
import { HandleBadge } from '../components/HandleBadge';
import {
  formatAvailability,
  formatDateShort,
  formatWeekdaySummary,
  getInitials,
  isValidHttpUrl,
  normalizeHttpUrl,
  sortWeekdays,
  WEEKDAY_OPTIONS,
} from '../utils/formatters';

function formatLinkLabel(url: string): string {
  try {
    const parsed = new URL(url);
    const path = parsed.pathname === '/' ? '' : parsed.pathname;
    return `${parsed.host}${path}`;
  } catch {
    return url;
  }
}

export function BuilderProfilePage() {
  const { userId = '', username = '' } = useParams<{ userId?: string; username?: string }>();
  const navigate = useNavigate();
  const { user } = useAuth();
  const [avatarLoadError, setAvatarLoadError] = useState(false);

  const normalizedHandle = username.trim().replace(/^@+/, '').toLowerCase();
  const lookupKey = normalizedHandle || userId;

  const profileQuery = useQuery({
    queryKey: ['public-profile', normalizedHandle ? `handle:${normalizedHandle}` : userId],
    queryFn: ({ signal }) =>
      normalizedHandle
        ? fetchPublicProfileByUsername(normalizedHandle, signal)
        : fetchPublicProfile(userId, signal),
    enabled: Boolean(lookupKey),
    retry: (failureCount, err) => {
      if (err instanceof ApiError && (err.status === 400 || err.status === 404)) {
        return false;
      }
      return failureCount < 1;
    },
  });

  const avatarUrl = profileQuery.data?.avatarUrl ?? '';
  useEffect(() => {
    setAvatarLoadError(false);
  }, [avatarUrl]);

  if (profileQuery.isPending) {
    return (
      <div className="container" style={{ maxWidth: 820, paddingTop: 32, paddingBottom: 56 }}>
        <div className="skeleton" style={{ width: 120, height: 18, marginBottom: 20 }} />
        <div className="card">
          <div style={{ display: 'flex', alignItems: 'center', gap: 16 }}>
            <div className="skeleton" style={{ width: 56, height: 56, borderRadius: 999 }} />
            <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 8 }}>
              <div className="skeleton" style={{ width: '48%', height: 26 }} />
              <div className="skeleton" style={{ width: '32%', height: 16 }} />
            </div>
          </div>
          <div className="skeleton" style={{ width: '100%', height: 72 }} />
          <div style={{ display: 'flex', gap: 8 }}>
            <div className="skeleton" style={{ width: 78, height: 26 }} />
            <div className="skeleton" style={{ width: 92, height: 26 }} />
          </div>
        </div>
      </div>
    );
  }

  if (profileQuery.isError) {
    const err = profileQuery.error;
    const apiErr = err instanceof ApiError ? err : null;
    return (
      <div className="container" style={{ maxWidth: 820, paddingTop: 32, paddingBottom: 56 }}>
        <Link to="/discover" className="back-link" style={{ marginBottom: 16 }}>
          <ArrowLeft size={15} aria-hidden="true" />
          Back to Discover
        </Link>
        <ErrorBanner
          title={apiErr?.status === 404 ? 'Builder profile not found' : 'Could not load profile'}
          message={err.message}
          onRetry={apiErr && (apiErr.status === 400 || apiErr.status === 404) ? undefined : () => profileQuery.refetch()}
        />
      </div>
    );
  }

  const profile = profileQuery.data;
  if (!profile) return null;

  const isSelf = user?.id === profile.userId;
  const normalizedAvatar = profile.avatarUrl ? normalizeHttpUrl(profile.avatarUrl) : '';
  const showAvatar = Boolean(normalizedAvatar && isValidHttpUrl(normalizedAvatar) && !avatarLoadError);
  const normalizedGithub = profile.githubUrl ? normalizeHttpUrl(profile.githubUrl) : '';
  const hasGithub = Boolean(normalizedGithub && isValidHttpUrl(normalizedGithub));
  const normalizedLinkedin = profile.linkedinUrl ? normalizeHttpUrl(profile.linkedinUrl) : '';
  const hasLinkedin = Boolean(normalizedLinkedin && isValidHttpUrl(normalizedLinkedin));
  const normalizedPortfolio = profile.portfolioUrl ? normalizeHttpUrl(profile.portfolioUrl) : '';
  const hasPortfolio = Boolean(normalizedPortfolio && isValidHttpUrl(normalizedPortfolio));
  const availableDays = sortWeekdays(profile.availableDays);

  return (
    <div className="container" style={{ maxWidth: 820, paddingTop: 28, paddingBottom: 56 }}>
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          gap: 12,
          flexWrap: 'wrap',
          marginBottom: 18,
        }}
      >
        <button
          type="button"
          className="back-link"
          style={{ background: 'transparent', border: 'none', cursor: 'pointer' }}
          onClick={() => navigate(-1)}
        >
          <ArrowLeft size={15} aria-hidden="true" />
          <span>Go Back</span>
        </button>

        {isSelf && (
          <Link to="/profile" className="btn btn-primary btn-sm">
            Edit My Profile
          </Link>
        )}
      </div>

      <article className="card card-lg" aria-label={`Public profile for ${profile.displayName}`}>
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            gap: 10,
            flexWrap: 'wrap',
          }}
        >
          <span className="chip chip-evergreen">Builder Profile</span>
          {profile.availability ? (
            <span className="chip chip-marigold">{formatAvailability(profile.availability)}</span>
          ) : (
            <span className="chip chip-neutral">Availability not set</span>
          )}
        </div>

        <div className="profile-preview-head">
          {showAvatar ? (
            <img
              src={normalizedAvatar}
              alt={`${profile.displayName}'s avatar`}
              className="avatar-lg-img"
              onError={() => setAvatarLoadError(true)}
            />
          ) : (
            <span className="avatar-lg" aria-hidden="true">
              {getInitials(profile.displayName)}
            </span>
          )}

          <div style={{ minWidth: 0 }}>
            <h1 className="page-title" style={{ fontSize: 32, overflowWrap: 'anywhere' }}>
              {profile.displayName}
            </h1>
            {profile.username && <HandleBadge username={profile.username} />}
            <p style={{ fontSize: 14, color: 'var(--ink-muted)', marginTop: 6 }}>
              Availability: <strong>{formatAvailability(profile.availability)}</strong>
              {availableDays.length > 0 && ` · ${formatWeekdaySummary(availableDays)}`}
            </p>
            {availableDays.length > 0 && (
              <div className="profile-days-strip" style={{ marginTop: 10 }} aria-label="Available weekdays">
                {WEEKDAY_OPTIONS.map((day) => (
                  <span
                    key={day.value}
                    className={`profile-day-dot${availableDays.includes(day.value) ? ' is-active' : ''}`}
                    title={`${day.label}: ${availableDays.includes(day.value) ? 'Available' : 'Unavailable'}`}
                  >
                    {day.shortLabel}
                  </span>
                ))}
              </div>
            )}
          </div>
        </div>

        {profile.bio ? (
          <p style={{ fontSize: 15, color: 'var(--ink-primary)', whiteSpace: 'pre-wrap' }}>
            {profile.bio}
          </p>
        ) : (
          <p style={{ fontSize: 14.5, color: 'var(--ink-subtle)' }}>
            This builder has not added a bio yet.
          </p>
        )}

        <div className="profile-links">
          <div className="profile-link-chips">
            {hasGithub && (
              <a
                href={normalizedGithub}
                target="_blank"
                rel="noopener noreferrer"
                className="profile-link-pill"
              >
                <GitHubIcon size={14} />
                <span>{formatLinkLabel(normalizedGithub)}</span>
                <ExternalLink size={12} aria-hidden="true" />
              </a>
            )}
            {hasLinkedin && (
              <a
                href={normalizedLinkedin}
                target="_blank"
                rel="noopener noreferrer"
                className="profile-link-pill is-linkedin"
              >
                <LinkedInIcon size={14} />
                <span>{formatLinkLabel(normalizedLinkedin)}</span>
                <ExternalLink size={12} aria-hidden="true" />
              </a>
            )}
            {hasPortfolio && (
              <a
                href={normalizedPortfolio}
                target="_blank"
                rel="noopener noreferrer"
                className="profile-link-pill"
              >
                <span>{formatLinkLabel(normalizedPortfolio)}</span>
                <ExternalLink size={12} aria-hidden="true" />
              </a>
            )}
            {!hasGithub && !hasLinkedin && !hasPortfolio && (
              <span style={{ color: 'var(--ink-subtle)', fontSize: 14 }}>
                No external links shared yet.
              </span>
            )}
          </div>
        </div>

        <div
          style={{
            display: 'flex',
            flexDirection: 'column',
            gap: 10,
            paddingTop: 14,
            borderTop: '1px solid var(--border-subtle)',
          }}
        >
          <span style={{ fontSize: 13, fontWeight: 700, color: 'var(--ink-muted)' }}>
            Skills ({profile.skills.length})
          </span>
          {profile.skills.length > 0 ? (
            <div className="skills-wrap">
              {profile.skills.map((skill) => (
                <SkillChip key={skill.id} name={skill.name} />
              ))}
            </div>
          ) : (
            <p className="field-hint">No skills listed yet.</p>
          )}
        </div>

        <div
          className="mono-meta"
          style={{ paddingTop: 12, borderTop: '1px solid var(--border-subtle)' }}
        >
          Profile updated {formatDateShort(profile.updatedAt)}
        </div>
      </article>
    </div>
  );
}
