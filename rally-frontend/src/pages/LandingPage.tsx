import { ArrowRight } from 'lucide-react';
import { Link } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { CATEGORY_OPTIONS } from '../utils/formatters';

function CollectiveRIllustration() {
  return (
    <div className="hero-visual" aria-label="Independent builder pieces forming the Rally mark">
      <svg
        width="100%"
        height="260"
        viewBox="0 0 360 260"
        fill="none"
        role="img"
        aria-labelledby="hero-svg-title"
        style={{ maxWidth: 360 }}
      >
        <title id="hero-svg-title">
          Independent builder nodes connecting into the three-part Rally R team emblem
        </title>

        {/* Orbit guide rings */}
        <circle
          cx="180"
          cy="130"
          r="98"
          stroke="#CDC6B8"
          strokeWidth="1.5"
          strokeDasharray="5 6"
        />
        <circle cx="180" cy="130" r="64" stroke="#EAE1D3" strokeWidth="1.5" />

        {/* Connection lines */}
        <line x1="68" y1="62" x2="146" y2="86" stroke="#7C766A" strokeWidth="1.5" strokeDasharray="3 4" />
        <line x1="292" y1="68" x2="210" y2="96" stroke="#7C766A" strokeWidth="1.5" strokeDasharray="3 4" />
        <line x1="284" y1="194" x2="206" y2="166" stroke="#7C766A" strokeWidth="1.5" strokeDasharray="3 4" />

        {/* Central assembled Collective R mark */}
        <g transform="translate(132, 66)">
          <rect
            x="-12"
            y="-12"
            width="120"
            height="152"
            rx="20"
            fill="#FFFFFF"
            stroke="#CDC6B8"
            strokeWidth="1.5"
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

        {/* Satellite builder chips */}
        <g transform="translate(26, 36)">
          <rect width="74" height="32" rx="16" fill="#00442D" />
          <text
            x="37"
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

        <g transform="translate(256, 42)">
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

        <g transform="translate(252, 182)">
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

  return (
    <>
      <section className="hero">
        <div className="container hero-grid">
          <div>
            <span className="eyebrow">Collaborative Project Teaming</span>
            <h1 className="hero-h1">Find builders who follow through.</h1>
            <p className="hero-lead">
              Rally helps students, indie makers, and engineers form small teams around open roles
              and step straight into a shared workspace for tasks, links, and team chat.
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
          </div>

          <CollectiveRIllustration />
        </div>
      </section>

      <section id="how-it-works" className="band band-inset">
        <div className="container">
          <h2 className="section-heading">How Rally works</h2>
          <p className="section-sub">
            A clear path from open project idea to active team collaboration without noisy feeds.
          </p>

          <div className="steps-grid">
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
                Search active projects by category, required skills, recruitment status, or upcoming
                deadlines before creating an account.
              </p>
            </article>

            <article className="step-card">
              <span
                className="step-num"
                style={{ background: 'var(--brand-coral)', color: 'var(--ink-primary)' }}
              >
                2
              </span>
              <h3 style={{ fontFamily: 'var(--font-display)', fontSize: 22, fontWeight: 700 }}>
                Apply for a real role
              </h3>
              <p style={{ color: 'var(--ink-muted)', fontSize: 15 }}>
                See open slots and required skills upfront. Pick a role or submit a general note,
                and track every decision in My Applications.
              </p>
            </article>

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
                Accepted teammates automatically join the Rally&apos;s private workspace with shared
                tasks, pinned links, and team chat.
              </p>
            </article>
          </div>
        </div>
      </section>

      <section id="categories" className="band">
        <div className="container">
          <h2 className="section-heading">Explore by project category</h2>
          <p className="section-sub">
            Jump straight into public Rallies recruiting collaborators right now.
          </p>

          <div className="cat-grid">
            {CATEGORY_OPTIONS.map((cat) => (
              <Link
                key={cat.value}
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
            ))}
          </div>
        </div>
      </section>

      <section className="band" style={{ borderTop: 'none', paddingTop: 12, paddingBottom: 68 }}>
        <div className="container">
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
        </div>
      </section>
    </>
  );
}
