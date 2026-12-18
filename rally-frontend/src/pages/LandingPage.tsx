import { useState } from 'react';
import {
  ArrowRight,
  AtSign,
  CheckCircle2,
  GitBranch,
  Image as ImageIcon,
  Sparkles,
  Users,
  Video,
} from 'lucide-react';
import { Link } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { Reveal } from '../components/Reveal';
import { CATEGORY_OPTIONS } from '../utils/formatters';

interface StoryTabItem {
  id: 'meetings' | 'github' | 'showcase';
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
    tabLabel: 'Live Rally Meet',
    badge: 'HD Audio, Video & Screen Share',
    title: 'Team calls that stay live while you work',
    description:
      'Spin up a voice or video sync straight inside your workspace. Keep the compact floating call bar open while browsing tasks, resources, or pull requests—or drop into audio-only mode anytime.',
    bullets: [
      'One-click microphone, camera, and screen share controls',
      'Movable mini call dock stays active across workspace tabs',
      'Meeting history log and clean auto-cleanup when everyone leaves',
    ],
    image: '/images/story-live-meeting.jpg',
    imageAlt: 'Teammates collaborating together inside a live Rally audio and video workspace call',
    captionLeft: 'Live Workspace Sync',
    captionRight: 'PERSISTENT ACROSS TABS',
    ctaLabel: 'Browse recruiting teams',
    ctaTo: '/discover',
  },
  {
    id: 'github',
    tabLabel: 'GitHub & Tasks',
    badge: 'Repository Sync + Execution',
    title: 'Turn real GitHub activity into team momentum',
    description:
      'Link your project repository once to see recent commits, language share, open pull requests, and open issues side-by-side with your workspace—or import an issue directly into a Rally task.',
    bullets: [
      'Live commit timeline, language breakdown, and PR visibility',
      'One-click GitHub issue import into tracked team tasks',
      'Real-time team chat paired with pinned resource links',
    ],
    image: '/images/story-github-tasks.jpg',
    imageAlt: 'Engineers connecting a GitHub repository to Rally tasks and recent commits',
    captionLeft: 'Linked GitHub Repository',
    captionRight: 'ISSUES -> RALLY TASKS',
    ctaLabel: 'Explore active Rallies',
    ctaTo: '/discover',
  },
  {
    id: 'showcase',
    tabLabel: 'Showcases & Teaming',
    badge: '@Handles & Project Visuals',
    title: 'Recruit clearly with real roles and project visuals',
    description:
      'Every builder has a unique @username handle, skills catalog tags, and avatar. Project owners showcase cover photos, team logos, and UI mockups alongside capacity-safe role slots.',
    bullets: [
      'Attach project cover art, logos, mockups, and builder avatars',
      'Invite teammates directly by unique @username handle',
      'Safe role and team capacities so openings never overfill',
    ],
    image: '/images/story-showcase-launch.jpg',
    imageAlt: 'Builders sharing project mockups, team logos, and profiles on Rally',
    captionLeft: 'Visual Project Showcase',
    captionRight: 'INVITE BY @HANDLE',
    ctaLabel: 'Start a Rally',
    ctaTo: '/rallies/new',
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
        <strong>Three roles. One shared team workspace.</strong>
        <span className="mono-meta" style={{ display: 'block', marginTop: 4 }}>
          DISCOVER · APPLY · COLLABORATE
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
            <span className="eyebrow">Collaborative Project Teaming</span>
            <h1 className="hero-h1">Find builders who follow through.</h1>
            <p className="hero-lead">
              Rally brings students, indie makers, and engineers together around real project roles,
              persistent live team calls, linked GitHub repositories, and shared workspaces.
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
                <span>Role-Based Teaming</span>
              </span>
              <span className="hero-capability-pill">
                <Video size={15} aria-hidden="true" />
                <span>Persistent Live Calls</span>
              </span>
              <span className="hero-capability-pill">
                <GitBranch size={15} aria-hidden="true" />
                <span>GitHub Repo Sync</span>
              </span>
              <span className="hero-capability-pill">
                <Sparkles size={15} aria-hidden="true" />
                <span>Visual Showcases</span>
              </span>
            </div>
          </div>

          <CollectiveRIllustration />
        </div>
      </section>

      <section id="inside-workspace" className="band band-story">
        <div className="container">
          <Reveal>
            <div className="story-header-row">
              <div>
                <h2 className="section-heading">Inside a Rally workspace</h2>
                <p className="section-sub" style={{ marginBottom: 0 }}>
                  Explore how teams recruit, sync over live audio/video, and turn code activity into shipped milestones.
                </p>
              </div>

              <div className="story-tabs" role="tablist" aria-label="Rally workspace capabilities">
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
                      {item.id === 'github' && <GitBranch size={15} aria-hidden="true" />}
                      {item.id === 'showcase' && <ImageIcon size={15} aria-hidden="true" />}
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

          <div className="highlights-grid">
            <Reveal delayMs={40}>
              <article className="highlight-card">
                <span className="highlight-icon-box" aria-hidden="true">
                  <Video size={18} />
                </span>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 19, fontWeight: 700 }}>
                  Floating Call Dock
                </h3>
                <p style={{ fontSize: 14, color: 'var(--ink-muted)' }}>
                  Keep your call active and draggable across workspace tabs without interrupting teammates.
                </p>
              </article>
            </Reveal>

            <Reveal delayMs={80}>
              <article className="highlight-card">
                <span className="highlight-icon-box" aria-hidden="true">
                  <GitBranch size={18} />
                </span>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 19, fontWeight: 700 }}>
                  GitHub Repo Sync
                </h3>
                <p style={{ fontSize: 14, color: 'var(--ink-muted)' }}>
                  Inspect commits, pull requests, and import open issues into Rally tasks in one click.
                </p>
              </article>
            </Reveal>

            <Reveal delayMs={120}>
              <article className="highlight-card">
                <span className="highlight-icon-box" aria-hidden="true">
                  <ImageIcon size={18} />
                </span>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 19, fontWeight: 700 }}>
                  Project Media Showcases
                </h3>
                <p style={{ fontSize: 14, color: 'var(--ink-muted)' }}>
                  Share UI mockups, project logos, and cover banners right on your Rally page.
                </p>
              </article>
            </Reveal>

            <Reveal delayMs={160}>
              <article className="highlight-card">
                <span className="highlight-icon-box" aria-hidden="true">
                  <AtSign size={18} />
                </span>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 19, fontWeight: 700 }}>
                  Unique @Handles
                </h3>
                <p style={{ fontSize: 14, color: 'var(--ink-muted)' }}>
                  Search builders by @username, verify skills, and invite people directly into your team.
                </p>
              </article>
            </Reveal>
          </div>
        </div>
      </section>

      <section id="how-it-works" className="band band-inset">
        <div className="container">
          <Reveal>
            <h2 className="section-heading">How Rally works</h2>
            <p className="section-sub">
              A clear path from open project idea to active team collaboration without noisy feeds.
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
                  Browse open Rallies
                </h3>
                <p style={{ color: 'var(--ink-muted)', fontSize: 15 }}>
                  Filter public projects by category, required skills, recruitment status, or upcoming
                  deadlines and review project visuals upfront.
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
                  Apply or invite by @handle
                </h3>
                <p style={{ color: 'var(--ink-muted)', fontSize: 15 }}>
                  See open slots and capacity limits before applying, or accept an owner invitation sent
                  straight to your unique @username handle.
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
                  Build in one workspace
                </h3>
                <p style={{ color: 'var(--ink-muted)', fontSize: 15 }}>
                  Step directly into shared tasks, pinned resources, real-time team chat, GitHub repo
                  updates, and persistent live calls.
                </p>
              </article>
            </Reveal>
          </div>
        </div>
      </section>

      <section id="categories" className="band">
        <div className="container">
          <Reveal>
            <h2 className="section-heading">Explore by project category</h2>
            <p className="section-sub">
              Jump straight into public Rallies recruiting collaborators right now.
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
              <div style={{ maxWidth: 560 }}>
                <h2
                  style={{
                    fontFamily: 'var(--font-display)',
                    fontSize: 32,
                    fontWeight: 800,
                    lineHeight: 1.15,
                    marginBottom: 8,
                  }}
                >
                  Ready to see who is recruiting?
                </h2>
                <p style={{ fontSize: 16, color: '#DCE5DD' }}>
                  Explore open Rallies publicly, or sign up in under a minute when you find a project
                  you want to build.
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
                  to={isAuthenticated ? '/my-rallies' : '/signup'}
                  className="btn btn-lg"
                  style={{
                    background: 'transparent',
                    color: '#FFFFFF',
                    borderColor: 'rgba(255,255,255,0.55)',
                  }}
                >
                  {isAuthenticated ? 'Open My Rallies' : 'Create Account'}
                </Link>
              </div>
            </div>
          </Reveal>
        </div>
      </section>
    </>
  );
}
