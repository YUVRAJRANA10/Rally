import type {
  ApplicationStatus,
  InvitationStatus,
  RallyCategory,
  RallyStatus,
  RecruitmentStatus,
  TaskPriority,
  TaskStatus,
} from '../api/types';
import {
  formatApplicationStatus,
  formatCategory,
  formatInvitationStatus,
  formatRallyStatus,
  formatRecruitmentStatus,
  formatTaskPriority,
  formatTaskStatus,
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

export function TaskStatusChip({ status }: { status: TaskStatus }) {
  const tone =
    status === 'DONE'
      ? 'chip-success'
      : status === 'IN_PROGRESS'
        ? 'chip-marigold'
        : 'chip-neutral';
  return <span className={`chip ${tone}`}>{formatTaskStatus(status)}</span>;
}

export function TaskPriorityChip({ priority }: { priority: TaskPriority }) {
  const tone =
    priority === 'HIGH'
      ? 'chip-destructive'
      : priority === 'MEDIUM'
        ? 'chip-marigold'
        : 'chip-neutral';
  return <span className={`chip ${tone}`}>{formatTaskPriority(priority)}</span>;
}
