import { useState } from 'react';
import {
  ArrowRight,
  CalendarClock,
  CheckCircle2,
  Download,
  FolderGit2,
  Link2,
  Rocket,
  Sparkles,
  Video,
} from 'lucide-react';
import { Link } from 'react-router';
import { DiscordIcon, GitHubIcon, GoogleCalendarIcon, LinkedInIcon } from './BrandIcons';

type DeckStageId = 'kickoff' | 'github' | 'calendar' | 'discord' | 'collaboration';

interface DeckStage {
  id: DeckStageId;
  eyebrow: string;
  title: string;
  shortDesc: string;
  headline: string;
  summary: string;
  windowLabel: string;
  statusChip: string;
  highlights: string[];
  ctaLabel: string;
  ctaTo: string;
}

const DECK_STAGES: DeckStage[] = [
  {
    id: 'kickoff',
    eyebrow: 'Launch Faster',
    title: 'Kickoff Templates & Invite Links',
    shortDesc: 'Start with preset roles & starter tasks, then bring friends via /join links.',
    headline: 'Go from raw idea to staffed team in under 2 minutes',
    summary:
      'Pick a Hackathon, Startup, or Open-Source blueprint with suggested roles and starter backlog tasks, or share an instant invite URL in WhatsApp or Discord so builders can jump straight into your workspace.',
    windowLabel: 'Rally Creation · Kickoff Studio',
    statusChip: 'New Workflow',
    highlights: [
      'Editable starter tasks auto-created in the board',
      'Shareable invite links with one-click accept & join',
      'Built-in role slots + custom skill tags',
    ],
    ctaLabel: 'Start from a template',
    ctaTo: '/rallies/new',
  },
  {
    id: 'github',
    eyebrow: 'Code Sync',
    title: 'GitHub Issues to Sprint Tasks',
    shortDesc: 'Connect any repo, convert open issues into tasks, and assign teammates.',
    headline: 'Turn real GitHub issues into Rally tasks without friction',
    summary:
      'Link a repository once in Project Details. Browse recent commits, open pull requests, and create linked workspace tasks straight from GitHub issues with automatic status visibility.',
    windowLabel: 'Workspace · GitHub Sync',
    statusChip: 'Tier 1 Live Sync',
    highlights: [
      'One-click import of GitHub issues as Rally tasks',
      'Live commit & PR feed inside the workspace dock',
      'Assign imported tasks directly to active builders',
    ],
    ctaLabel: 'Discover active builds',
    ctaTo: '/discover',
  },
  {
    id: 'calendar',
    eyebrow: 'Time & Voice',
    title: 'Scheduled Calls, .ics & Voice Rooms',
    shortDesc: 'Schedule syncs with email invites, Google Calendar, and floating calls.',
    headline: 'Schedule standups by email and stay in live calls across tabs',
    summary:
      'Plan upcoming syncs with timezone-aware Google Calendar shortcuts, downloadable .ics invites sent right to teammates’ inboxes, and persistent audio/video rooms you can maximize or minimize anywhere.',
    windowLabel: 'Workspace · Meetings & Calendar',
    statusChip: 'Email + .ics Ready',
    highlights: [
      'Automatic .ics calendar emails + in-app live call pings',
      'Add to Google Calendar or Apple/Outlook in one click',
      'Floating call room stays connected across chat & tasks',
    ],
    ctaLabel: 'Explore how workspaces run',
    ctaTo: '/discover',
  },
  {
    id: 'discord',
    eyebrow: 'Team Alerts',
    title: 'Discord Webhook Broadcasts',
    shortDesc: 'Relay new roles, accepted builders, tasks, and calls straight to Discord.',
    headline: 'Keep your existing Discord server synced automatically',
    summary:
      'Drop in a Discord webhook URL once—no heavy bot permissions required. Choose exactly which Rally events post crisp rich embeds to your team channel.',
    windowLabel: 'Workspace · Discord Integration',
    statusChip: 'Zero-Bot Setup',
    highlights: [
      'Event toggles for calls, tasks, invites, and open roles',
      'Live embed preview before saving your webhook',
      'Built-in connection test & instant delivery status',
    ],
    ctaLabel: 'See live workspaces',
    ctaTo: '/discover',
  },
  {
    id: 'collaboration',
    eyebrow: 'Team Flow',
    title: 'Resources, Chat & Deep Profiles',
    shortDesc: 'Protected file downloads, real-time chat, and weekday schedule profiles.',
    headline: 'Built for late-night builds from file handoffs to scheduling',
    summary:
      'Share Figma/Notion links or upload downloadable docs safely without exposing storage links, chat live with unread badges, and match teammates by GitHub, LinkedIn, and weekday availability.',
    windowLabel: 'Workspace & Profiles · Continuity',
    statusChip: 'Protected Files',
    highlights: [
      'Clean file uploads with secure direct-download controls',
      'Weekday availability badges + LinkedIn & GitHub profiles',
      'Top-right notification bell + Night Mode pull-chain lamp',
    ],
    ctaLabel: 'Customize your profile',
    ctaTo: '/profile',
  },
];

function renderStageIcon(id: DeckStageId) {
  switch (id) {
    case 'kickoff':
      return <Rocket size={17} aria-hidden="true" />;
    case 'github':
      return <GitHubIcon size={17} />;
    case 'calendar':
      return <CalendarClock size={17} aria-hidden="true" />;
    case 'discord':
      return <DiscordIcon size={17} />;
    case 'collaboration':
      return <Sparkles size={17} aria-hidden="true" />;
  }
}

export function HomeFeatureDeck() {
  const [activeId, setActiveId] = useState<DeckStageId>('kickoff');
  const active = DECK_STAGES.find((s) => s.id === activeId) ?? DECK_STAGES[0];

  return (
    <section
      id="workflow-deck"
      className="band home-bento-band"
      aria-labelledby="workflow-deck-heading"
    >
      <div className="container">
        <div className="home-deck-header">
          <div>
            <span className="eyebrow">Built for every stage of a build</span>
            <h2 id="workflow-deck-heading" className="section-heading" style={{ marginTop: 10 }}>
              Every Rally workflow, working together
            </h2>
            <p className="section-sub">
              Explore the complete toolkit — from AI-free kickoff blueprints and invite links to
              GitHub task imports, Discord embeds, scheduled `.ics` calls, and deep builder profiles.
            </p>
          </div>
        </div>

        <div className="home-product-deck">
          <div className="home-deck-nav" role="tablist" aria-label="Rally platform capabilities">
            {DECK_STAGES.map((stage) => {
              const selected = stage.id === active.id;
              return (
                <button
                  key={stage.id}
                  type="button"
                  role="tab"
                  aria-selected={selected}
                  className={`home-deck-btn${selected ? ' is-active' : ''}`}
                  onClick={() => setActiveId(stage.id)}
                >
                  <span className="home-deck-icon">{renderStageIcon(stage.id)}</span>
                  <div style={{ minWidth: 0 }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                      <strong style={{ fontSize: 14.5 }}>{stage.title}</strong>
                      <span className="chip chip-neutral" style={{ fontSize: 10.5, padding: '1px 7px' }}>
                        {stage.eyebrow}
                      </span>
                    </div>
                    <p style={{ fontSize: 13, color: 'var(--ink-muted)', marginTop: 3 }}>
                      {stage.shortDesc}
                    </p>
                  </div>
                </button>
              );
            })}
          </div>

          <div
            key={active.id}
            className="home-deck-stage"
            role="tabpanel"
            aria-label={active.title}
          >
            <div>
              <div className="home-deck-stage-top">
                <div style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                  <span className="mac-dots" aria-hidden="true">
                    <span className="mac-dot is-close" />
                    <span className="mac-dot is-min" />
                    <span className="mac-dot is-max" />
                  </span>
                  <span className="mono-meta">{active.windowLabel}</span>
                </div>
                <span className="chip chip-evergreen">{active.statusChip}</span>
              </div>

              <h3
                style={{
                  fontFamily: 'var(--font-display)',
                  fontSize: 'clamp(22px, 2.3vw, 27px)',
                  lineHeight: 1.18,
                  marginTop: 14,
                }}
              >
                {active.headline}
              </h3>
              <p style={{ fontSize: 14.5, color: 'var(--ink-muted)', marginTop: 8 }}>
                {active.summary}
              </p>
            </div>

            {/* Interactive Visual Surface per workflow */}
            <div className="home-deck-canvas">
              {active.id === 'kickoff' && (
                <>
                  <div className="home-mock-row">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                      <Rocket size={15} color="var(--brand-evergreen)" aria-hidden="true" />
                      <strong>Startup MVP Blueprint</strong>
                    </span>
                    <span className="chip chip-success">3 Starter Tasks</span>
                  </div>
                  <div className="home-mock-row">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                      <Link2 size={15} color="var(--brand-evergreen)" aria-hidden="true" />
                      <span>joinrally.dev/join/crosssense-team</span>
                    </span>
                    <span className="chip chip-evergreen">Invite Link Active</span>
                  </div>
                </>
              )}

              {active.id === 'github' && (
                <>
                  <div className="home-mock-row">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                      <FolderGit2 size={15} color="var(--brand-evergreen)" aria-hidden="true" />
                      <strong>#42 · OAuth session refresh fallback</strong>
                    </span>
                    <span className="chip chip-evergreen">Linked to Task</span>
                  </div>
                  <div className="home-mock-row">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                      <CheckCircle2 size={15} color="var(--success-ink)" aria-hidden="true" />
                      <span>Assigned to @yuvraj · Priority: High</span>
                    </span>
                    <span className="mono-meta">Open PR #45</span>
                  </div>
                </>
              )}

              {active.id === 'calendar' && (
                <>
                  <div className="home-mock-row">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                      <Video size={15} color="var(--brand-evergreen)" aria-hidden="true" />
                      <strong>Architecture Review · 30 min</strong>
                    </span>
                    <span className="chip chip-success">Email + .ics sent</span>
                  </div>
                  <div className="home-mock-row">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                      <GoogleCalendarIcon size={15} />
                      <span>Google Calendar · Outlook · Apple Calendar</span>
                    </span>
                    <span className="chip chip-amber">In-app ping ready</span>
                  </div>
                </>
              )}

              {active.id === 'discord' && (
                <>
                  <div className="home-mock-row">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                      <DiscordIcon size={15} />
                      <strong>#engineering-updates webhook connected</strong>
                    </span>
                    <span className="chip chip-success">Live Embeds</span>
                  </div>
                  <div className="home-mock-row">
                    <span>Posts open roles, accepted members, tasks &amp; calls</span>
                    <span className="mono-meta">No bot needed</span>
                  </div>
                </>
              )}

              {active.id === 'collaboration' && (
                <>
                  <div className="home-mock-row">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                      <Download size={15} color="var(--brand-evergreen)" aria-hidden="true" />
                      <strong>architecture-v2.pdf · Direct Download</strong>
                    </span>
                    <span className="chip chip-evergreen">Protected</span>
                  </div>
                  <div className="home-mock-row">
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                      <LinkedInIcon size={15} />
                      <span>Mon – Fri availability · GitHub &amp; LinkedIn</span>
                    </span>
                    <span className="chip chip-neutral">Team Profile</span>
                  </div>
                </>
              )}
            </div>

            <div className="home-deck-footer">
              <div className="home-capability-strip">
                {active.highlights.map((item) => (
                  <span key={item} className="chip chip-neutral" style={{ fontSize: 12 }}>
                    <CheckCircle2 size={12} color="var(--brand-evergreen)" aria-hidden="true" />
                    <span>{item}</span>
                  </span>
                ))}
              </div>
              <Link to={active.ctaTo} className="btn btn-primary btn-sm">
                <span>{active.ctaLabel}</span>
                <ArrowRight size={14} aria-hidden="true" />
              </Link>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
