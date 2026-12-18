import { useEffect, useMemo, useState } from 'react';
import { ChevronLeft, ChevronRight, Maximize2, X } from 'lucide-react';
import type { RallyMediaResponse } from '../api/types';
import { isValidHttpUrl } from '../utils/formatters';

interface RallyShowcaseGalleryProps {
  title?: string;
  mediaItems?: RallyMediaResponse[] | null;
  compact?: boolean;
}

export function RallyShowcaseGallery({
  title = 'Project Showcase',
  mediaItems,
  compact = false,
}: RallyShowcaseGalleryProps) {
  const validSlides = useMemo(() => {
    if (!mediaItems || mediaItems.length === 0) return [];
    return [...mediaItems]
      .filter((item) => isValidHttpUrl(item.imageUrl))
      .sort((a, b) => a.displayOrder - b.displayOrder);
  }, [mediaItems]);

  const [activeIndex, setActiveIndex] = useState(0);
  const [lightboxOpen, setLightboxOpen] = useState(false);

  useEffect(() => {
    if (activeIndex >= validSlides.length) {
      setActiveIndex(0);
    }
  }, [activeIndex, validSlides.length]);

  useEffect(() => {
    if (!lightboxOpen) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setLightboxOpen(false);
      } else if (event.key === 'ArrowRight' && validSlides.length > 1) {
        setActiveIndex((prev) => (prev + 1) % validSlides.length);
      } else if (event.key === 'ArrowLeft' && validSlides.length > 1) {
        setActiveIndex((prev) => (prev - 1 + validSlides.length) % validSlides.length);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [lightboxOpen, validSlides.length]);

  if (validSlides.length === 0) {
    return null;
  }

  const current = validSlides[activeIndex] ?? validSlides[0];

  return (
    <section className="card" aria-label={title}>
      <div className="card-head">
        <h2 className="section-h2">{title}</h2>
        <span className="mono-meta">
          {activeIndex + 1} / {validSlides.length}
        </span>
      </div>

      <div className={`showcase-stage${compact ? ' is-compact' : ''}`}>
        <img
          src={current.imageUrl}
          alt={current.caption || `${title} slide ${activeIndex + 1}`}
          className="showcase-main-img"
          onClick={() => setLightboxOpen(true)}
        />
        <button
          type="button"
          className="btn btn-secondary btn-sm showcase-expand-btn"
          onClick={() => setLightboxOpen(true)}
          aria-label="Open full-size preview"
        >
          <Maximize2 size={13} aria-hidden="true" />
          <span>Expand</span>
        </button>

        {validSlides.length > 1 && (
          <>
            <button
              type="button"
              className="showcase-nav-btn is-prev"
              onClick={() =>
                setActiveIndex((prev) => (prev - 1 + validSlides.length) % validSlides.length)
              }
              aria-label="Previous showcase image"
            >
              <ChevronLeft size={18} aria-hidden="true" />
            </button>
            <button
              type="button"
              className="showcase-nav-btn is-next"
              onClick={() => setActiveIndex((prev) => (prev + 1) % validSlides.length)}
              aria-label="Next showcase image"
            >
              <ChevronRight size={18} aria-hidden="true" />
            </button>
          </>
        )}
      </div>

      {current.caption && <p className="showcase-caption">{current.caption}</p>}

      {validSlides.length > 1 && (
        <div className="showcase-thumbs" role="tablist" aria-label="Choose showcase slide">
          {validSlides.map((slide, idx) => (
            <button
              key={slide.id}
              type="button"
              role="tab"
              aria-selected={idx === activeIndex}
              aria-label={slide.caption || `View image ${idx + 1}`}
              className={`showcase-thumb-btn${idx === activeIndex ? ' active' : ''}`}
              onClick={() => setActiveIndex(idx)}
            >
              <img
                src={slide.imageUrl}
                alt={slide.caption || `Thumbnail ${idx + 1}`}
                className="showcase-thumb-img"
              />
            </button>
          ))}
        </div>
      )}

      {lightboxOpen && (
        <div
          className="showcase-lightbox"
          role="dialog"
          aria-modal="true"
          aria-label={current.caption || title}
          onClick={() => setLightboxOpen(false)}
        >
          <div className="showcase-lightbox-inner" onClick={(e) => e.stopPropagation()}>
            <button
              type="button"
              className="btn btn-secondary btn-sm showcase-lightbox-close"
              onClick={() => setLightboxOpen(false)}
              aria-label="Close image preview"
            >
              <X size={16} aria-hidden="true" />
              <span>Close</span>
            </button>
            <img
              src={current.imageUrl}
              alt={current.caption || `${title} slide ${activeIndex + 1}`}
              className="showcase-lightbox-img"
            />
            {current.caption && <p className="showcase-lightbox-caption">{current.caption}</p>}
          </div>
        </div>
      )}
    </section>
  );
}
