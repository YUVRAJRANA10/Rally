import type { RallyCategory, TaskPriority } from '../api/types';

export interface KickoffRolePreset {
  title: string;
  description: string;
  slotsTotal: string;
  suggestedSkills: string[];
}

export interface KickoffStarterTaskPreset {
  title: string;
  description: string;
  priority: TaskPriority;
}

export interface KickoffTemplate {
  id: 'custom' | 'hackathon' | 'startup' | 'academic' | 'open_source';
  name: string;
  badge: string;
  blurb: string;
  category: RallyCategory;
  maxMembers: string;
  descriptionTemplate: string;
  openRoles: KickoffRolePreset[];
  starterTasks: KickoffStarterTaskPreset[];
}

export const KICKOFF_TEMPLATES: KickoffTemplate[] = [
  {
    id: 'custom',
    name: 'Blank / Custom',
    badge: 'Start fresh',
    blurb: 'Empty canvas with full control over description, roles, and tasks.',
    category: 'HACKATHON',
    maxMembers: '5',
    descriptionTemplate: '',
    openRoles: [],
    starterTasks: [],
  },
  {
    id: 'hackathon',
    name: '48-Hour Hackathon',
    badge: 'Weekend Sprint',
    blurb: 'Rapid scope lock, end-to-end prototype, and crisp judge demo.',
    category: 'HACKATHON',
    maxMembers: '4',
    descriptionTemplate: [
      'Goal: Build and demo a working end-to-end prototype before submission freeze.',
      '',
      'What we are building:',
      '- Core problem and target user workflow',
      '- Single clear happy path for live judging',
      '',
      'How we work:',
      '- Daily async sync in Rally Chat + quick live check-ins before each milestone.',
    ].join('\n'),
    openRoles: [
      {
        title: 'Frontend & UX Builder',
        description: 'Own user flow, responsive UI polish, and live demo states.',
        slotsTotal: '1',
        suggestedSkills: ['react', 'typescript', 'figma', 'tailwind css'],
      },
      {
        title: 'Backend & API Engineer',
        description: 'Ship data models, API endpoints, and hosting setup.',
        slotsTotal: '1',
        suggestedSkills: ['java', 'spring boot', 'node.js', 'postgresql'],
      },
    ],
    starterTasks: [
      {
        title: 'Lock MVP scope and core demo path',
        description: 'Agree on must-have features vs out-of-scope cuts for the 48h window.',
        priority: 'HIGH',
      },
      {
        title: 'Scaffold repository, auth, and deploy pipeline',
        description: 'Push base starter app and verify shared preview environment works.',
        priority: 'HIGH',
      },
      {
        title: 'Integrate core frontend and API workflow',
        description: 'Connect primary user journey cleanly with real data.',
        priority: 'MEDIUM',
      },
      {
        title: 'Prepare 3-minute pitch and backup demo recording',
        description: 'Finalize slides, demo script, and fallback video before submission.',
        priority: 'MEDIUM',
      },
    ],
  },
  {
    id: 'startup',
    name: 'Startup MVP',
    badge: 'Zero to v1',
    blurb: 'Product discovery, v1 build, landing flow, and first design partners.',
    category: 'STARTUP',
    maxMembers: '5',
    descriptionTemplate: [
      'Vision: Launch a focused v1 web product and validate it with early users.',
      '',
      'First 4 weeks:',
      '- Validate pain points with 5 target users',
      '- Ship clean core workflow with telemetry and feedback loop',
      '',
      'Collaboration cadence: Weekly sprint planning in Workspace Tasks + shared resource docs.',
    ].join('\n'),
    openRoles: [
      {
        title: 'Full-Stack Product Engineer',
        description: 'Deliver user-facing features end to end across UI and API.',
        slotsTotal: '1',
        suggestedSkills: ['react', 'typescript', 'postgresql', 'node.js'],
      },
      {
        title: 'Product Designer',
        description: 'Shape onboarding UX, design tokens, and prototype flows.',
        slotsTotal: '1',
        suggestedSkills: ['figma', 'ui/ux', 'product design'],
      },
    ],
    starterTasks: [
      {
        title: 'Document target persona and top 3 user pain points',
        description: 'Capture hypotheses and success metrics inside Workspace Resources.',
        priority: 'HIGH',
      },
      {
        title: 'Create clickable v1 wireframes for core flow',
        description: 'Map signup, activation step, and main workspace screens.',
        priority: 'MEDIUM',
      },
      {
        title: 'Build and deploy v1 MVP workflow',
        description: 'Ship core flow to production-like staging for user testing.',
        priority: 'HIGH',
      },
      {
        title: 'Run onboarding sessions with first 5 test users',
        description: 'Collect qualitative notes and turn blockers into backlog tasks.',
        priority: 'MEDIUM',
      },
    ],
  },
  {
    id: 'academic',
    name: 'Academic Capstone',
    badge: 'Research & Build',
    blurb: 'Literature scan, methodology, reproducible experiments, and report.',
    category: 'ACADEMIC',
    maxMembers: '4',
    descriptionTemplate: [
      'Research Objective: Investigate, prototype, and benchmark a measurable solution for our capstone milestone.',
      '',
      'Deliverables:',
      '- Literature comparison and dataset/architecture specification',
      '- Working prototype with reproducible evaluation benchmarks',
      '- Final technical report and presentation deck',
    ].join('\n'),
    openRoles: [
      {
        title: 'Research & Data Lead',
        description: 'Own baseline benchmarks, experiments, and result analysis.',
        slotsTotal: '1',
        suggestedSkills: ['python', 'pytorch', 'sql'],
      },
      {
        title: 'Systems & Integration Builder',
        description: 'Package prototype cleanly with demo interface and reproducible setup.',
        slotsTotal: '1',
        suggestedSkills: ['python', 'react', 'docker'],
      },
    ],
    starterTasks: [
      {
        title: 'Compile related-work summary and baseline benchmarks',
        description: 'Share key papers and comparison table in Workspace Resources.',
        priority: 'HIGH',
      },
      {
        title: 'Finalize methodology and evaluation metrics',
        description: 'Define datasets, test splits, and hypothesis criteria.',
        priority: 'HIGH',
      },
      {
        title: 'Implement reproducible experiment pipeline',
        description: 'Automate training/testing scripts cleanly in GitHub repo.',
        priority: 'MEDIUM',
      },
      {
        title: 'Draft milestone paper sections and demo slides',
        description: 'Assign abstract, methodology, and results figures across teammates.',
        priority: 'LOW',
      },
    ],
  },
  {
    id: 'open_source',
    name: 'Open-Source Sprint',
    badge: 'Community Build',
    blurb: 'Maintainer roadmap, good first issues, CI tests, and release prep.',
    category: 'OPEN_SOURCE',
    maxMembers: '6',
    descriptionTemplate: [
      'Mission: Build an open-source developer tool or library that is welcoming for contributors.',
      '',
      'Immediate priorities:',
      '- Clear CONTRIBUTING guidelines and architecture overview',
      '- Automated CI checks for every PR',
      '- Curated starter issues ready for new builders',
    ].join('\n'),
    openRoles: [
      {
        title: 'Core Maintainer',
        description: 'Review PRs, shape core API design, and guide architecture.',
        slotsTotal: '1',
        suggestedSkills: ['typescript', 'go', 'rust', 'docker'],
      },
      {
        title: 'DX & Documentation Contributor',
        description: 'Write clear examples, quickstarts, and test coverage.',
        slotsTotal: '1',
        suggestedSkills: ['react', 'markdown', 'github actions'],
      },
    ],
    starterTasks: [
      {
        title: 'Add README quickstart and CONTRIBUTING guide',
        description: 'Make local setup take under 5 minutes for new contributors.',
        priority: 'HIGH',
      },
      {
        title: 'Configure CI workflow for automated lint and tests',
        description: 'Protect main branch with fast status checks.',
        priority: 'HIGH',
      },
      {
        title: 'Create 3 scoped "good first issue" tickets in GitHub',
        description: 'Import starter issues directly into Rally Workspace Tasks.',
        priority: 'MEDIUM',
      },
      {
        title: 'Prepare v0.1 changelog and release checklist',
        description: 'Track remaining blockers ahead of initial public tag.',
        priority: 'LOW',
      },
    ],
  },
];
