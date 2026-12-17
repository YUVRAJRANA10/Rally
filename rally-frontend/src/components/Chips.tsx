import type {
  ApplicationStatus,
  InvitationStatus,
  RallyCategory,
  RallyStatus,
  RecruitmentStatus,
} from '../api/types';
import {
  formatApplicationStatus,
  formatCategory,
  formatInvitationStatus,
  formatRallyStatus,
  formatRecruitmentStatus,
} from '../utils/formatters';

export function CategoryChip({ category }: { category: RallyCategory }) {
  return <span className="chip chip-category">{formatCategory(category)}</span>;
}

export function RallyStatusChip({ status }: { status: RallyStatus }) {
  const tone =
    status === 'ACTIVE'
      ? 'chip-evergreen'
      : status === 'COMPLETED'
        ? 'chip-success'
        : 'chip-neutral';
  return <span className={`chip ${tone}`}>{formatRallyStatus(status)}</span>;
}

export function RecruitmentChip({ status }: { status: RecruitmentStatus }) {
  const tone = status === 'OPEN' ? 'chip-success' : 'chip-neutral';
  return <span className={`chip ${tone}`}>{formatRecruitmentStatus(status)}</span>;
}

export function ApplicationStatusChip({ status }: { status: ApplicationStatus }) {
  const tone =
    status === 'ACCEPTED'
      ? 'chip-success'
      : status === 'PENDING'
        ? 'chip-marigold'
        : status === 'REJECTED'
          ? 'chip-destructive'
          : 'chip-neutral';
  return <span className={`chip ${tone}`}>{formatApplicationStatus(status)}</span>;
}

export function InvitationStatusChip({ status }: { status: InvitationStatus }) {
  const tone =
    status === 'ACCEPTED'
      ? 'chip-success'
      : status === 'PENDING'
        ? 'chip-marigold'
        : 'chip-neutral';
  return <span className={`chip ${tone}`}>{formatInvitationStatus(status)}</span>;
}

export function SkillChip({ name }: { name: string }) {
  return <span className="skill-chip">{name}</span>;
}
