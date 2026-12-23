import { useState, type ReactNode } from 'react';
import {
  ArrowRight,
  CheckCircle2,
  Compass,
  FolderKanban,
  GitBranch,
  Layers,
  LayoutGrid,
  ListChecks,
  MessageSquare,
  Users,
  Video,
} from 'lucide-react';
import { Link } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { DiscordIcon } from '../components/BrandIcons';
import { HomeFeatureDeck } from '../components/HomeFeatureDeck';
import { Reveal } from '../components/Reveal';
import { CATEGORY_OPTIONS } from '../utils/formatters';

interface StoryTabItem {
  id: 'meetings' | 'execution' | 'teamship';
  tabLabel: string;
  badge: string;
  title: string;
  description: string;
  bullets: string[];
  image: string;
  imageAlt: string;
  captionLeft: string;
  captionRight: string;
  ctaLabel: string;
  ctaTo: string;
}

const STORY_TABS: StoryTabItem[] = [
  {
    id: 'meetings',
    tabLabel: 'Live Calls Across Tabs',
    badge: 'Built-In Team Meetings',
    title: 'Stay in a live call while reviewing tasks, links, or PRs',
    description:
      'Launch HD audio, video, or screen sharing straight inside your project room—no calendar links or external apps to chase. Keep the movable mini call dock live as your team moves through Tasks, Resources, and GitHub together.',
    bullets: [
      'Instant voice, camera, and screen share controls inside the workspace',
      'Persistent mini call bar stays connected across every Rally tab',
      'Automatic session log inside Meetings with clean room wrap-up',
    ],
    image: '/images/story-live-meeting.jpg',
    imageAlt: 'Teammates collaborating together inside a live Rally audio and video workspace call',
    captionLeft: 'Live Workspace Sync',
    captionRight: 'PERSISTENT ACROSS TABS',
    ctaLabel: 'Start a Rally',
    ctaTo: '/rallies/new',
  },
  {
    id: 'execution',
    tabLabel: 'Tasks, Links & GitHub',
    badge: 'Tasks + Resources + Code',
    title: 'Keep tasks, product docs, and GitHub activity aligned',
    description:
      'Track sprints in a focused To Do, In Progress, and Done board with clear owners and due dates. Pin Figma specs and test links in Resources so docs stay findable, and link your GitHub repository to turn open issues directly into Rally tasks.',
    bullets: [
      'Task assignments, priorities, and deadlines tied to team members',
      'Dedicated Resource library so designs and docs never vanish in chat',
      'Live commits, open PRs, and one-click GitHub issue-to-task import',
    ],
    image: '/images/story-github-tasks.jpg',
    imageAlt: 'Teammates reviewing a Rally task board alongside linked GitHub repository commits',
    captionLeft: 'Unified Product Execution',
    captionRight: 'TASKS · RESOURCES · GITHUB',
    ctaLabel: 'Browse Active Teams',
    ctaTo: '/discover',
  },
  {
    id: 'teamship',
    tabLabel: 'Full Team Continuity',
    badge: 'From Day-One Squads to Launch',
    title: 'Manage people, roles, and project lifecycles in one room',
    description:
      'Whether you bring your full squad from day one or grow through open roles, Rally keeps people and product state connected. Run private invite-only teams, close recruiting once full, transfer ownership if leads change, and archive finished work cleanly.',
    bullets: [
      'Works for existing private squads as smoothly as recruiting teams',
      'Explicit role clarity, capacity locks, and seamless ownership handoff',
      'Completed and Archived states preserve project history read-only',
    ],
    image: '/images/story-showcase-launch.jpg',
    imageAlt: 'A product team reviewing hardware prototypes and app screens together',
    captionLeft: 'People & Product Continuity',
    captionRight: 'PRIVATE OR PUBLIC RALLIES',
    ctaLabel: 'Launch Your Team Room',
    ctaTo: '/rallies/new',
  },
];

interface WorkspaceModuleItem {
  id: string;
  name: string;
  roleTag: string;
  summary: string;
  icon: ReactNode;
}

const WORKSPACE_MODULES: WorkspaceModuleItem[] = [
  {
    id: 'overview',
    name: 'Overview',
    roleTag: 'ROSTER & LIFECYCLE',
    summary:
      'See active members, roles, open capacity, task progress, recent activity, and clean ownership handoffs in one place.',
    icon: <Compass size={18} />,
  },
  {
    id: 'tasks',
    name: 'Tasks',
    roleTag: 'EXECUTION BOARD',
    summary:
      'Plan To Do, In Progress, and Done work with priority levels, member assignees, and delivery deadlines.',
    icon: <ListChecks size={18} />,
  },
  {
    id: 'resources',
    name: 'Resources',
    roleTag: 'SPECS & FILES',
    summary:
      'Organize Figma prototypes, docs, and protected downloadable files with direct download controls and clean handoffs.',
    icon: <FolderKanban size={18} />,
  },
  {
    id: 'github',
    name: 'GitHub',
    roleTag: 'CODE & ISSUE SYNC',
    summary:
      'Link your repository once to monitor recent commits, open pull requests, and convert GitHub issues straight into tasks.',
    icon: <GitBranch size={18} />,
  },
  {
    id: 'discord',
    name: 'Discord',
    roleTag: 'TEAM WEBHOOK ALERTS',
    summary:
      'Send automatic rich embeds to your team’s Discord channel whenever roles open, builders join, tasks update, or calls start.',
    icon: <DiscordIcon size={18} />,
  },
  {
    id: 'chat',
    name: 'Chat',
    roleTag: 'TEAM MESSAGING',
    summary:
      'Keep project discussions scoped strictly to your team with real-time delivery, typing indicators, and unread counts.',
    icon: <MessageSquare size={18} />,
  },
  {
    id: 'meetings',
    name: 'Meetings',
    roleTag: 'SCHEDULED & LIVE CALLS',
    summary:
      'Schedule upcoming syncs with email + .ics calendar invites or spin up persistent audio/video calls across workspace tabs.',
    icon: <Video size={18} />,
  },
];

function CollectiveRIllustration() {
  return (
    <div className="hero-visual" aria-label="Independent builder pieces forming the Rally mark">
      <svg
        width="100%"
        height="268"
        viewBox="0 0 360 268"
        fill="none"
        role="img"
        aria-labelledby="hero-svg-title"
        className="hero-orbit-svg"
        style={{ maxWidth: 372 }}
      >
        <title id="hero-svg-title">
          Independent builder nodes orbiting and connecting into the three-part Rally R team emblem
        </title>

        {/* Outer spiraling rim + orbital role nodes */}
        <g className="hero-orbit-outer">
          <circle
            cx="180"
            cy="134"
            r="108"
            stroke="#BEB3A0"
            strokeWidth="1.5"
            strokeDasharray="6 7"
          />
          <path
            d="M 180 26 A 108 108 0 0 1 284 106"
            stroke="#00442D"
            strokeWidth="2.2"
            strokeLinecap="round"
            opacity="0.7"
          />
          <path
            d="M 76 162 A 108 108 0 0 1 132 38"
            stroke="#FE694C"
            strokeWidth="2.2"
            strokeLinecap="round"
            opacity="0.8"
          />
          <circle cx="180" cy="26" r="5" fill="#00442D" />
          <circle cx="274" cy="188" r="4.5" fill="#FFB840" />
          <circle cx="84" cy="182" r="4.5" fill="#FE694C" />
        </g>

        {/* Counter-rotating mid dashed rim */}
        <g className="hero-orbit-mid">
          <circle
            cx="180"
            cy="134"
            r="84"
            stroke="#C9BFA9"
            strokeWidth="1.5"
            strokeDasharray="10 6 3 6"
          />
        </g>

        {/* Inner subtle ring */}
        <g className="hero-orbit-inner">
          <circle
            cx="180"
            cy="134"
            r="64"
            stroke="#DED4C3"
            strokeWidth="1.5"
            strokeDasharray="4 4"
          />
        </g>

        {/* Animated dashed connection lines flowing inward */}
        <line
          x1="72"
          y1="62"
          x2="148"
          y2="92"
          stroke="#6D665B"
          strokeWidth="1.75"
          strokeDasharray="4 5"
          className="hero-tether"
        />
        <line
          x1="288"
          y1="70"
          x2="210"
          y2="98"
          stroke="#6D665B"
          strokeWidth="1.75"
          strokeDasharray="4 5"
          className="hero-tether hero-tether-delay"
        />
        <line
          x1="280"
          y1="196"
          x2="206"
          y2="168"
          stroke="#6D665B"
          strokeWidth="1.75"
          strokeDasharray="4 5"
          className="hero-tether"
        />

        {/* Central assembled Collective R mark */}
        <g transform="translate(132, 70)" className="hero-center-emblem">
          <rect
            x="-12"
            y="-12"
            width="120"
            height="152"
            rx="22"
            fill="#FFFFFF"
            stroke="#BDB2A0"
            strokeWidth="1.75"
          />
          {/* Spine (Evergreen) */}
          <rect x="16" y="16" width="24" height="96" rx="12" fill="#00442D" />
          {/* Loop (Coral) */}
          <path
            d="M46 16H64C78.3594 16 90 27.6406 90 42C90 56.3594 78.3594 68 64 68H46V16Z"
            fill="#FE694C"
          />
          {/* Kickstand (Marigold) */}
          <path d="M46 76H70L90 112H63L46 84V76Z" fill="#FFB840" />
        </g>

        {/* Satellite builder chips with subtle staggered float */}
        <g transform="translate(24, 38)">
          <g className="hero-node hero-node-1">
            <rect width="76" height="32" rx="16" fill="#00442D" />
            <text
              x="38"
              y="20"
              textAnchor="middle"
              fill="#FFFFFF"
              fontFamily="'PT Sans', sans-serif"
              fontSize="12"
              fontWeight="700"
            >
              Backend
            </text>
          </g>
        </g>

        <g transform="translate(254, 44)">
          <g className="hero-node hero-node-2">
            <rect width="78" height="32" rx="16" fill="#FE694C" />
            <text
              x="39"
              y="20"
              textAnchor="middle"
              fill="#1F1B12"
              fontFamily="'PT Sans', sans-serif"
              fontSize="12"
              fontWeight="700"
            >
              Design
            </text>
          </g>
        </g>

        <g transform="translate(250, 184)">
          <g className="hero-node hero-node-3">
            <rect width="84" height="32" rx="16" fill="#FFB840" />
            <text
              x="42"
              y="20"
              textAnchor="middle"
              fill="#1F1B12"
              fontFamily="'PT Sans', sans-serif"
              fontSize="12"
              fontWeight="700"
            >
              Frontend
            </text>
          </g>
        </g>
      </svg>

      <div style={{ textAlign: 'center', fontSize: 13.5, color: 'var(--ink-muted)' }}>
        <strong>One shared home for people, plan, and product.</strong>
        <span className="mono-meta" style={{ display: 'block', marginTop: 4 }}>
          ASSEMBLE · MANAGE · SHIP
        </span>
      </div>
    </div>
  );
}

export function LandingPage() {
  const { isAuthenticated } = useAuth();
  const [activeStoryId, setActiveStoryId] = useState<StoryTabItem['id']>('meetings');
  const activeStory = STORY_TABS.find((item) => item.id === activeStoryId) ?? STORY_TABS[0];

  return (
    <>
      <section className="hero">
        <div className="container hero-grid">
          <div>
            <span className="eyebrow">Team Management &amp; Product Workspace</span>
            <h1 className="hero-h1">One home to rally your team and run the build.</h1>
            <p className="hero-lead">
              Whether you need missing teammates or already have your squad, Rally brings people
              management, tasks, shared resources, GitHub sync, real-time chat, and persistent
              live meetings into a single dedicated room.
            </p>
            <div className="hero-cta-row">
              <Link to="/discover" className="btn btn-primary btn-lg">
                <span>Discover Rallies</span>
                <ArrowRight size={18} aria-hidden="true" />
              </Link>
              <Link
                to="/rallies/new"
                state={{ from: '/rallies/new', reason: 'Sign in to create and publish a Rally.' }}
                className="btn btn-secondary btn-lg"
              >
                Start a Rally
              </Link>
            </div>

            <div className="hero-capabilities" aria-label="Core Rally capabilities">
              <span className="hero-capability-pill">
                <Users size={15} aria-hidden="true" />
                <span>Open Recruiting or Existing Squads</span>
              </span>
              <span className="hero-capability-pill">
                <LayoutGrid size={15} aria-hidden="true" />
                <span>Unified 7-Tab Workspace</span>
              </span>
              <span className="hero-capability-pill">
                <Video size={15} aria-hidden="true" />
                <span>Persistent Live Meetings</span>
              </span>
            </div>
          </div>

          <CollectiveRIllustration />
        </div>
      </section>

      <section id="why-rally" className="band band-inset">
        <div className="container">
          <Reveal>
            <h2 className="section-heading">Why teams switch to Rally</h2>
            <p className="section-sub is-wide">
              Great projects stall when recruiting, team coordination, files, code updates, and
              meetings live across five disconnected apps.
            </p>
          </Reveal>

          <div className="value-grid">
            <Reveal delayMs={40}>
              <article className="value-card">
                <span className="value-kicker">Already Have a Team</span>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 22, fontWeight: 700 }}>
                  Manage an existing squad from day one
                </h3>
                <p style={{ color: 'var(--ink-muted)', fontSize: 15 }}>
                  Already formed your group offline? Spin up a private invite-only Rally, invite
                  your members, close recruiting immediately, and keep every task, link, call, and
                  conversation organized in one place.
                </p>
              </article>
            </Reveal>

            <Reveal delayMs={90}>
              <article className="value-card">
                <span className="value-kicker">Need Collaborators</span>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 22, fontWeight: 700 }}>
                  Recruit for real roles, not noisy threads
                </h3>
                <p style={{ color: 'var(--ink-muted)', fontSize: 15 }}>
                  Define open slots, required skills, deadlines, and strict team capacities upfront.
                  Accepted applicants and invited teammates step directly into the project room
                  with zero manual setup.
                </p>
              </article>
            </Reveal>

            <Reveal delayMs={140}>
              <article className="value-card">
                <span className="value-kicker">Built to Finish</span>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 22, fontWeight: 700 }}>
                  One durable workspace until you ship
                </h3>
                <p style={{ color: 'var(--ink-muted)', fontSize: 15 }}>
                  Closing recruitment never closes collaboration. Your workspace stays active while
                  you build, supports clean ownership handoff if leads change, and preserves finished
                  projects read-only when completed or archived.
                </p>
              </article>
            </Reveal>
          </div>
        </div>
      </section>

      <Reveal>
        <HomeFeatureDeck />
      </Reveal>

      <section id="inside-workspace" className="band band-story">
        <div className="container">
          <Reveal>
            <div className="story-header-row">
              <div>
                <h2 className="section-heading">Inside a Rally workspace</h2>
                <p className="section-sub is-wide" style={{ marginBottom: 0 }}>
                  Every Rally gives your team one connected home—designed so live discussion, task
                  execution, documentation, and code move forward side by side.
                </p>
              </div>

              <div className="story-tabs" role="tablist" aria-label="Rally workspace workflows">
                {STORY_TABS.map((item) => {
                  const active = item.id === activeStory.id;
                  return (
                    <button
                      key={item.id}
                      type="button"
                      role="tab"
                      aria-selected={active}
                      className={`story-tab${active ? ' is-active' : ''}`}
                      onClick={() => setActiveStoryId(item.id)}
                    >
                      {item.id === 'meetings' && <Video size={15} aria-hidden="true" />}
                      {item.id === 'execution' && <GitBranch size={15} aria-hidden="true" />}
                      {item.id === 'teamship' && <Layers size={15} aria-hidden="true" />}
                      <span>{item.tabLabel}</span>
                    </button>
                  );
                })}
              </div>
            </div>
          </Reveal>

          <Reveal delayMs={60}>
            <div className="story-stage-card" role="tabpanel" aria-label={activeStory.tabLabel}>
              <div key={activeStory.id} className="story-stage-grid story-fade">
                <div className="story-photo-frame">
                  <img
                    src={activeStory.image}
                    alt={activeStory.imageAlt}
                    width={1600}
                    height={900}
                  />
                  <div className="story-photo-caption">
                    <strong style={{ color: 'var(--ink-primary)' }}>{activeStory.captionLeft}</strong>
                    <span className="mono-meta">{activeStory.captionRight}</span>
                  </div>
                </div>

                <div className="story-stage-copy">
                  <span className="chip chip-neutral">{activeStory.badge}</span>
                  <h3>{activeStory.title}</h3>
                  <p>{activeStory.description}</p>

                  <ul className="story-bullet-list">
                    {activeStory.bullets.map((bullet) => (
                      <li key={bullet}>
                        <CheckCircle2 size={17} aria-hidden="true" />
                        <span>{bullet}</span>
                      </li>
                    ))}
                  </ul>

                  <Link
                    to={activeStory.ctaTo}
                    state={
                      activeStory.ctaTo === '/rallies/new'
                        ? { from: '/rallies/new', reason: 'Sign in to create and publish a Rally.' }
                        : undefined
                    }
                    className="btn btn-primary"
                  >
                    <span>{activeStory.ctaLabel}</span>
                    <ArrowRight size={16} aria-hidden="true" />
                  </Link>
                </div>
              </div>
            </div>
          </Reveal>

          <div className="modules-block">
            <Reveal>
              <div className="modules-subhead">
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 24, fontWeight: 700 }}>
                  Everything inside one Rally room
                </h3>
                <span className="mono-meta">SEVEN INTEGRATED WORKSPACE TABS</span>
              </div>
            </Reveal>

            <div className="modules-grid">
              {WORKSPACE_MODULES.map((mod, idx) => (
                <Reveal key={mod.id} delayMs={Math.min(idx * 40, 200)}>
                  <article className="module-card">
                    <div className="module-card-top">
                      <span className="highlight-icon-box" aria-hidden="true">
                        {mod.icon}
                      </span>
                      <span className="mono-meta">{mod.roleTag}</span>
                    </div>
                    <h4 style={{ fontFamily: 'var(--font-display)', fontSize: 20, fontWeight: 700 }}>
                      {mod.name}
                    </h4>
                    <p style={{ fontSize: 14.5, color: 'var(--ink-muted)' }}>{mod.summary}</p>
                  </article>
                </Reveal>
              ))}
            </div>
          </div>
        </div>
      </section>

      <section id="how-it-works" className="band band-inset">
        <div className="container">
          <Reveal>
            <h2 className="section-heading">How Rally works</h2>
            <p className="section-sub is-wide">
              Start by recruiting missing skills or start with the team you already trust—either path
              leads into the exact same structured product workspace.
            </p>
          </Reveal>

          <div className="steps-grid">
            <Reveal delayMs={40}>
              <article className="step-card">
                <span
                  className="step-num"
                  style={{ background: 'var(--brand-evergreen)', color: '#FFFFFF' }}
                >
                  1
                </span>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 22, fontWeight: 700 }}>
                  Launch public or invite-only
                </h3>
                <p style={{ color: 'var(--ink-muted)', fontSize: 15 }}>
                  Create your Rally with project scope, category, capacity, and deadlines. Open role
                  listings if you are recruiting, or keep it private for your existing team.
                </p>
              </article>
            </Reveal>

            <Reveal delayMs={100}>
              <article className="step-card">
                <span
                  className="step-num"
                  style={{ background: 'var(--brand-coral)', color: 'var(--ink-primary)' }}
                >
                  2
                </span>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 22, fontWeight: 700 }}>
                  Bring the right people in
                </h3>
                <p style={{ color: 'var(--ink-muted)', fontSize: 15 }}>
                  Review incoming applications against exact role slots, invite known teammates
                  directly by handle, and close recruitment anytime your roster is complete.
                </p>
              </article>
            </Reveal>

            <Reveal delayMs={160}>
              <article className="step-card">
                <span
                  className="step-num"
                  style={{ background: 'var(--brand-marigold)', color: 'var(--ink-primary)' }}
                >
                  3
                </span>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 22, fontWeight: 700 }}>
                  Manage the build in one place
                </h3>
                <p style={{ color: 'var(--ink-muted)', fontSize: 15 }}>
                  Run daily work inside Overview, Tasks, Resources, GitHub, Chat, and live Calls—then
                  transfer leadership or archive cleanly when your project wraps.
                </p>
              </article>
            </Reveal>
          </div>
        </div>
      </section>

      <section id="categories" className="band">
        <div className="container">
          <Reveal>
            <h2 className="section-heading">Built for focused project teams</h2>
            <p className="section-sub is-wide">
              Designed specifically for collaborative builds—not generic social feeds—across four
              core project tracks.
            </p>
          </Reveal>

          <div className="cat-grid">
            {CATEGORY_OPTIONS.map((cat, idx) => (
              <Reveal key={cat.value} delayMs={Math.min(idx * 40, 200)}>
                <Link
                  to={`/discover?category=${cat.value}`}
                  className="cat-card"
                >
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                    <span style={{ fontFamily: 'var(--font-display)', fontSize: 22, fontWeight: 700 }}>
                      {cat.label}
                    </span>
                    <span style={{ fontSize: 14, color: 'var(--ink-muted)' }}>{cat.blurb}</span>
                  </div>
                  <span
                    style={{
                      fontSize: 13.5,
                      fontWeight: 700,
                      color: 'var(--brand-evergreen)',
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 5,
                    }}
                  >
                    Browse {cat.label} <ArrowRight size={14} aria-hidden="true" />
                  </span>
                </Link>
              </Reveal>
            ))}
          </div>
        </div>
      </section>

      <section className="band" style={{ borderTop: 'none', paddingTop: 12, paddingBottom: 68 }}>
        <div className="container">
          <Reveal>
            <div className="cta-banner">
              <div style={{ maxWidth: 580 }}>
                <h2
                  style={{
                    fontFamily: 'var(--font-display)',
                    fontSize: 32,
                    fontWeight: 800,
                    lineHeight: 1.15,
                    marginBottom: 8,
                  }}
                >
                  Ready to bring your team and build together?
                </h2>
                <p style={{ fontSize: 16, color: '#DCE5DD' }}>
                  Explore open projects looking for builders, or launch a private workspace for the
                  team you already have.
                </p>
              </div>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 12 }}>
                <Link
                  to="/discover"
                  className="btn btn-lg"
                  style={{ background: '#FFFFFF', color: 'var(--brand-evergreen)' }}
                >
                  Explore Discover
                </Link>
                <Link
                  to={isAuthenticated ? '/my-rallies' : '/rallies/new'}
                  state={
                    isAuthenticated
                      ? undefined
                      : { from: '/rallies/new', reason: 'Sign in to create your project workspace.' }
                  }
                  className="btn btn-lg"
                  style={{
                    background: 'transparent',
                    color: '#FFFFFF',
                    borderColor: 'rgba(255,255,255,0.55)',
                  }}
                >
                  {isAuthenticated ? 'Open My Rallies' : 'Start a Rally'}
                </Link>
              </div>
            </div>
          </Reveal>
        </div>
      </section>
    </>
  );
}
