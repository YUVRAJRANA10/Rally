# Rally — Project Plan & Engineering Vision

## 1. Project Overview

**Project Name:** Rally

**Tagline:** Find your team. Build together.

Rally is a platform that helps people discover projects, find teammates with complementary skills, form teams, and collaborate within a persistent project workspace.

The platform solves two connected problems:

1. People have ideas or want to participate in projects but struggle to find teammates with the right skills, interests, and commitment.
2. After forming a team, collaboration is scattered across messaging applications, task tools, documents, meetings, and other platforms.

Rally connects both stages into one platform:

**Discover → Form a Team → Collaborate → Complete the Project**

Rally should not be merely a team-finding platform. The team discovery process is the beginning of the product; the persistent workspace is what keeps the team together and productive.

---

## 2. Target Use Cases

Rally should support only project/team-oriented use cases that naturally require people to form a team and collaborate.

### 2.1 Hackathons

- Discover teams participating in a hackathon.
- Create a team before the event.
- Recruit missing skills or roles.
- Join an existing team.
- Manage work during the hackathon.
- Collaborate until submission or event completion.

### 2.2 College and Academic Projects

- Semester projects.
- Major academic projects.
- Technical projects.
- Research and experimentation projects.

### 2.3 Startup and Product Development

- Find co-builders for an idea.
- Recruit technical or non-technical contributors.
- Develop an MVP.
- Organize the team and product development.

### 2.4 Open Source

- Find contributors.
- Recruit contributors for particular roles or skills.
- Organize tasks and contributions.
- Maintain a persistent collaborative workspace.

These four categories define the initial scope.

Rally should not become a general-purpose social network, job portal, event platform, study group platform, or generic community application.

---

## 3. Product Philosophy

Rally should be built around the following principles:

### 3.1 Team First

The team and project are the central entities of the product.

Everything else exists to help people find, form, manage, and work with a team.

### 3.2 Discovery Must Lead to Collaboration

Finding a team is not the end of the user journey.

Once a team is formed, Rally should provide an environment in which members can actually work together.

### 3.3 Workspace Persistence

Recruitment and collaboration are separate concerns.

A team may stop recruiting because:

- It has reached its capacity.
- Its owner manually closes recruitment.
- Its recruitment deadline has expired.

However, the workspace remains active until the project is completed, cancelled, or archived.

### 3.4 Simple Product, Strong Engineering

Rally should have a relatively understandable user experience while its backend handles the complexity of:

- Permissions.
- Team membership.
- Recruitment workflows.
- Concurrent operations.
- Data consistency.
- Realtime communication.
- Notifications.
- Project lifecycle management.

### 3.5 Avoid Technology for Technology's Sake

Every technology must solve an identifiable problem.

We do not want:

- Microservices without a genuine need.
- Artificial AI features.
- Unnecessary infrastructure.
- Excessive abstractions.
- Overly complicated architecture.
- Multiple technologies solving the same problem without justification.

---

## 4. Core User Journey

### 4.1 A User Looking for a Team

1. Registers or logs into Rally.
2. Creates a profile containing skills, interests, experience, and relevant links.
3. Explores available Rallies.
4. Searches or filters projects based on category, skills, technology, availability, and other relevant attributes.
5. Opens a Rally listing.
6. Views the project's description, team members, skills required, roles available, deadlines, and team status.
7. Requests to join.
8. The owner reviews the request.
9. The owner accepts or rejects it.
10. Upon acceptance, the user becomes a team member and gains access to the Rally Room.

### 4.2 A User Creating a Team

1. Creates a Rally.
2. Provides project details.
3. Selects the project type.
4. Defines team capacity.
5. Adds the existing team members or establishes the founding team.
6. Defines required skills and open roles.
7. Adds a recruitment deadline and project deadline where relevant.
8. Publishes the Rally.
9. Receives applications.
10. Accepts or rejects applicants.
11. Recruitment closes when the team is full or recruitment is manually/automatically closed.
12. The team continues working in its Rally Room.

### 4.3 The Rally Room

The Rally Room is the persistent collaborative environment associated with a project.

Planned capabilities:

- Project overview.
- Members and roles.
- Persistent chat.
- Task board.
- Task assignments.
- Shared resources.
- Project updates and activity history.
- Notifications.
- Meetings.

The workspace must remain accessible after recruitment closes.

---

## 5. Core Functional Domains

The backend should be designed around clearly separated business domains.

### 5.1 Authentication and Identity

Responsible for:

- Registration.
- Login.
- Authentication.
- Session/token management.
- Refresh and logout.
- Password security.
- Account management.

### 5.2 User Profiles

Responsible for:

- User profile information.
- Skills.
- Interests.
- Experience.
- Technology preferences.
- Links and portfolio.
- Availability, where appropriate.

### 5.3 Rally Management

Responsible for:

- Rally creation.
- Rally updates.
- Rally visibility.
- Project categories.
- Team capacity.
- Required roles.
- Project deadlines.
- Recruitment deadlines.
- Project lifecycle.

### 5.4 Discovery

Responsible for:

- Browse Rallies.
- Search.
- Filtering.
- Pagination.
- Sorting.
- Skill-based discovery.
- Relevant matching or ranking, if justified.

Discovery should initially prioritize reliable search and filters over complicated recommendation algorithms.

### 5.5 Recruitment

Responsible for:

- Join requests.
- Application management.
- Invitations.
- Accepting applicants.
- Rejecting applicants.
- Withdrawing applications.
- Recruitment closing and reopening, where permitted.
- Capacity enforcement.
- Membership creation.

This domain must be designed with concurrency and data consistency in mind.

### 5.6 Membership and Permissions

Responsible for:

- Team membership.
- Owner privileges.
- Member roles.
- Member removal.
- Member departure.
- Ownership transfer, if supported.
- Workspace access control.

### 5.7 Workspace

Responsible for:

- Project workspace.
- Overview.
- Team information.
- Shared resources.
- Project updates.
- Activity history.

### 5.8 Task Management

Responsible for:

- Task creation.
- Task descriptions.
- Task status.
- Task priority.
- Assignment.
- Due dates.
- Comments, if included in MVP.
- Task board updates.

### 5.9 Communication

Responsible for:

- Team chat.
- Message persistence.
- Message history.
- Realtime message delivery.
- Typing indicators.
- Presence.
- Unread state.
- Room access control.

### 5.10 Notifications

Responsible for:

- Join request received.
- Join request accepted or rejected.
- Invitation received.
- Membership changes.
- Task assignment.
- Mentions.
- Relevant project events.

Notifications should be persisted where they represent important events, rather than relying exclusively on realtime delivery.

### 5.11 Meetings

Rally should eventually support in-platform audio/video meetings.

Planned capabilities:

- Start or join a meeting from a Rally Room.
- Camera and microphone controls.
- Audio-only participation.
- Participant management.
- Screen sharing.
- Meeting access control.
- Meeting history or metadata.

The platform should not attempt to build its own media transport infrastructure in the initial version.

A managed WebRTC infrastructure provider such as LiveKit is a candidate.

---

## 6. Rally Lifecycle

Rally lifecycle and recruitment lifecycle must be separate.

### Project Lifecycle

Conceptually:

- Active
- Completed
- Cancelled
- Archived

### Recruitment Lifecycle

Conceptually:

- Open
- Closed

Recruitment can close because:

- Team capacity is reached.
- Owner manually closes recruitment.
- Recruitment deadline passes.
- Project is cancelled.

Closing recruitment must not automatically terminate the workspace.

The team should be able to continue chatting, working on tasks, sharing resources, and conducting meetings while the project remains active.

Archived projects may become read-only, subject to the final retention and access policy.

The exact state machine, allowed transitions, and edge cases must be designed and documented before implementation.

---

## 7. Engineering Expectations

Rally is intended to be a serious full-stack engineering project and a deployed product.

We want meaningful backend engineering rather than superficial feature implementation.

Areas of importance:

### Data Consistency

- Prevent duplicate memberships.
- Prevent invalid recruitment state.
- Keep applications and membership consistent.
- Enforce team capacity.
- Handle simultaneous operations safely.

### Concurrency

We must investigate race conditions in operations such as:

- Accepting multiple applicants for the final team slot.
- Duplicate application submissions.
- Concurrent task modifications.
- Simultaneous membership changes.

Correctness must be enforced at the backend and database level, not merely through frontend checks.

### Security

- Secure authentication.
- Password hashing.
- Token management.
- Authorization.
- Resource-level access control.
- Input validation.
- Rate limiting.
- Secure socket connections.
- Meeting token security.
- Protection against unauthorized resource access.

### Realtime Reliability

- Authenticated socket connections.
- Authorized room membership.
- Persistent messages.
- Correct event delivery.
- Reconnection handling.
- State synchronization.
- Appropriate handling of users who disconnect.

### Maintainability

- Clear module boundaries.
- Separation of concerns.
- Consistent naming.
- Reusable validation.
- Predictable exception handling.
- Structured logging.
- Testable business logic.

### Testing

Testing should cover:

- Unit tests.
- Integration tests.
- API tests.
- Security and authorization.
- Database behavior.
- Transactional operations.
- Concurrent recruitment.
- Realtime events.
- Critical user journeys.

Testing should be designed around behavior and business invariants, not merely code coverage percentages.

---

## 8. Architecture Exploration — Not Yet Fixed

The architecture previously discussed is a starting point, not an unquestionable specification.

Preferred direction:

- Java.
- Spring Boot.
- PostgreSQL.
- A modular monolith.
- REST APIs.
- Realtime communication.
- Redis where justified.
- Managed media infrastructure for video meetings.

However, before implementation, the AI architecture agent must critically evaluate this direction.

It should consider:

- Whether Spring Boot is the right backend framework for this project.
- Whether PostgreSQL is the appropriate database.
- Whether the modular monolith is the best initial architecture.
- Whether any proposed infrastructure is unnecessary.
- How modules should be separated.
- Which modules should own which entities and business rules.
- Which communication mechanisms are required.
- Whether Redis is needed immediately or later.
- Which realtime architecture best fits Rally.
- Which meeting provider best fits the product and deployment requirements.

The agent may recommend changes, but it must explain the reasoning, tradeoffs, cost, complexity, and impact on learning and development.

No architecture should be changed silently.

---

## 9. Architecture and Design Deliverables

Before major implementation begins, we want a comprehensive engineering design proposal.

The agent should investigate and propose the following.

### 9.1 System Architecture

- High-level architecture.
- Architecture diagram.
- Component responsibilities.
- Request and event flows.
- External services.
- Deployment architecture.
- Data flow.

### 9.2 Modular Backend Design

For each proposed module:

- Responsibility.
- Scope.
- Owned entities.
- Services and business logic.
- APIs.
- Dependencies on other modules.
- What it must not handle.

We want meaningful boundaries, not simply a folder for every noun in the product.

### 9.3 Folder and File Structure

Propose the actual backend repository structure.

For every important folder and file, explain:

- Why it exists.
- What belongs inside it.
- Which layer it belongs to.
- What responsibilities it has.
- Which files it should not depend on.

Because we are new to Spring Boot, the structure should be understandable and teach good backend development practices without unnecessary abstractions.

### 9.4 Database Design

Propose the database design based on Rally's actual use cases.

Include:

- Entities.
- Relationships.
- ER diagram.
- Primary keys.
- Foreign keys.
- Constraints.
- Unique constraints.
- Indexes.
- Data types.
- Lifecycle fields.
- Soft-delete decisions, if applicable.
- Transaction boundaries.

Provide proposed schema and DDL where useful, but explain the reasoning behind the design.

Evaluate relational modeling carefully, especially:

- Users.
- Rallies.
- Memberships.
- Join requests.
- Invitations.
- Roles.
- Tasks.
- Messages.
- Notifications.
- Resources.
- Meetings.

Do not assume every concept requires its own table if there is no meaningful reason.

### 9.5 API Design

Propose:

- API structure.
- Resource naming.
- HTTP methods.
- Request/response formats.
- Validation.
- Error response format.
- Pagination.
- Authentication requirements.
- Authorization requirements.

Document major endpoints and their responsibilities.

### 9.6 Realtime Design

Investigate:

- WebSocket architecture.
- STOMP or alternatives.
- Socket/connection authentication.
- Room access control.
- Event naming.
- Event payloads.
- Message persistence.
- Presence.
- Typing indicators.
- Reconnection.
- State synchronization.
- Notification delivery.

### 9.7 Security Design

Design authentication and authorization.

Consider:

- Password hashing.
- Access and refresh tokens.
- Refresh token rotation or revocation strategy.
- Authentication filters.
- Role-based authorization.
- Resource-level authorization.
- Rally ownership.
- Member permissions.
- WebSocket authorization.
- Rate limiting.
- Validation.
- Security risks and mitigation.

### 9.8 Business Logic and Algorithms

Identify the important backend logic that requires deliberate design.

Examples:

- Rally discovery and filtering.
- Skill matching.
- Recruitment workflow.
- Team capacity management.
- Applicant acceptance.
- Membership lifecycle.
- Rally state transitions.
- Task state transitions.
- Notification generation.
- Meeting authorization.

For each meaningful algorithm or workflow:

- Explain the problem.
- Propose an approach.
- Explain its complexity where relevant.
- Discuss alternatives.
- Identify edge cases.

### 9.9 Concurrency and Transactions

Identify operations that require atomicity or consistency.

Investigate:

- Concurrent applicant acceptance.
- Team capacity enforcement.
- Duplicate requests.
- Membership creation.
- Application state transitions.
- Concurrent task updates.

Propose specific database-level and application-level strategies.

Do not simply add `@Transactional` and assume concurrency is solved.

### 9.10 Testing Strategy

Propose:

- Unit testing approach.
- Integration testing approach.
- API testing.
- Database testing.
- Security testing.
- Concurrency testing.
- WebSocket testing.
- Critical end-to-end scenarios.

Identify which behaviors must be verified before deployment.

### 9.11 Deployment and Infrastructure

Investigate a realistic deployment strategy.

Consider:

- Frontend hosting.
- Backend hosting.
- Database hosting.
- Redis hosting, if required.
- WebSocket support.
- Environment configuration.
- Secrets management.
- Docker.
- CI/CD.
- Logs.
- Monitoring.
- Health checks.
- Backups.

Avoid choosing infrastructure that is unnecessarily expensive or operationally complicated for an early-stage product.

### 9.12 Phased Implementation Plan

Create a development roadmap with:

- Phases.
- Features.
- Dependencies.
- Deliverables.
- Acceptance criteria.
- Testing requirements.

The order should minimize rewrites and allow us to validate the core product early.

---

## 10. Learning Philosophy

We are building Rally while learning the Spring Boot ecosystem and stronger backend engineering practices.

The objective is not to have AI generate an entire codebase that we cannot understand.

We want to learn:

- How Spring Boot applications are structured.
- Dependency injection.
- Controllers and services.
- Repository patterns.
- JPA and Hibernate.
- Database relationships.
- Transactions.
- Spring Security.
- REST API design.
- WebSocket communication.
- Testing.
- Concurrency.
- Backend architecture.
- Deployment.

The AI should explain important engineering decisions and unfamiliar concepts when they arise.

However, explanations should be proportional.

We do not need an explanation of every line of code, every getter, or every obvious syntax detail.

We want to understand:

- Why a design was chosen.
- What problem it solves.
- Why alternatives were rejected.
- What the important implementation details are.
- What risks or tradeoffs exist.

We should learn by implementing real features and understanding the architecture behind them.

---

## 11. AI Agent Operating Rules

AI agents working on Rally must follow these rules.

### 11.1 Read Context First

Before working:

- Read this `plan.md`.
- Inspect existing files.
- Read architecture documentation, if present.
- Read the progress tracker.
- Understand what is already implemented.
- Identify the current approved decisions.

Never assume the repository is empty or recreate files unnecessarily.

### 11.2 Do Not Redesign Everything

Do not automatically replace:

- The framework.
- The database.
- The architecture.
- The module structure.
- The naming conventions.
- The existing implementation.

If a change is genuinely beneficial, propose it with reasoning before making a major architectural modification.

### 11.3 No Unapproved Architecture Changes

Major decisions require discussion and approval.

This includes:

- Switching frameworks.
- Switching databases.
- Moving to microservices.
- Introducing new infrastructure.
- Changing authentication architecture.
- Reworking module boundaries.
- Adding expensive external services.

### 11.4 Work Within Defined Scope

Do not implement features that are not part of the current phase.

Do not expand the scope because a technology makes another feature possible.

### 11.5 Explain Significant Changes

For substantial work, report:

- What was implemented.
- Why it was implemented that way.
- Files or modules affected.
- Important design decisions.
- Tests performed.
- Results.
- Remaining issues.

### 11.6 Do Not Claim Completion Without Verification

Never claim tests passed, features work, APIs are operational, or deployment succeeded unless those results were actually verified.

Distinguish clearly between:

- Implemented.
- Tested.
- Verified.
- Pending.
- Planned.

---

## 12. Preferred AI-Assisted Development Workflow

### Stage 1 — Architecture and Planning

Use a capable reasoning/coding model to investigate Rally and produce a comprehensive proposal.

No major code implementation during this stage.

The output should be a reviewed architecture and implementation plan.

### Stage 2 — Decision Review

We review the proposal and decide:

- What to accept.
- What to modify.
- What to reject.
- What to defer.

Architecture decisions should be documented so later agents do not repeatedly reopen them.

### Stage 3 — Foundation

Implement the approved foundation:

- Project setup.
- Dependencies.
- Configuration.
- Database connection.
- Migration system.
- Common error handling.
- Logging.
- Validation.
- Testing.
- Docker setup, as appropriate.

Verify the foundation before proceeding.

### Stage 4 — Feature-by-Feature Development

Implement one coherent domain at a time.

For each feature:

1. Understand the use case.
2. Review the approved design.
3. Identify the files and modules affected.
4. Implement.
5. Test.
6. Review the diff.
7. Verify behavior.
8. Update documentation and progress.

### Stage 5 — Review and Hardening

Use a separate review pass when the change is sufficiently important.

Focus on:

- Correctness.
- Security.
- Data consistency.
- Concurrency.
- Maintainability.
- Test quality.
- Architectural violations.

### Stage 6 — Deployment and Real Usage

Deploy Rally.

Test the product as actual users would use it.

Gather feedback.

Fix problems based on real usage rather than continuously adding speculative features.

---

## 13. Initial MVP Boundary

The initial product should focus on making this complete workflow functional:

1. User registration and authentication.
2. Profile and skills.
3. Create a Rally.
4. Discover and search Rallies.
5. View team and open roles.
6. Apply to join.
7. Owner reviews applications.
8. Accept/reject applications.
9. Team capacity enforcement.
10. Membership and access control.
11. Persistent Rally Room.
12. Basic task board.
13. Project resources.
14. Persistent team chat.
15. Notifications for important events.

Meetings are part of the product vision, but should be implemented after the core workspace, permissions, and realtime architecture are stable.

The MVP should not be delayed by advanced recommendation algorithms, complex analytics, or integrations that are not necessary for the core workflow.

---

## 14. Success Criteria

Rally is not considered successful merely because it compiles or contains many features.

The initial success criteria are:

- A user can create an account and establish a useful profile.
- A user can create a Rally.
- Other users can discover it.
- Users can apply to join.
- The owner can review applications.
- Teams cannot exceed capacity.
- Membership permissions are enforced.
- Recruitment can close independently of the workspace.
- Team members can collaborate in a persistent workspace.
- Tasks can be managed.
- Chat is reliable and persistent.
- Important notifications are delivered and stored.
- The application is deployed.
- The codebase is understandable and maintainable.
- The architecture and implementation decisions can be explained confidently.
- At least a small group of real users can test the platform.

We must not fabricate usage, performance metrics, scale, or impact.

---

## 15. Final Engineering Principle

Build Rally as a real product with sound backend engineering.

Prefer:

- Correctness over speed.
- Clear architecture over unnecessary complexity.
- Explicit business rules over scattered logic.
- Secure defaults.
- Database integrity.
- Meaningful tests.
- Incremental implementation.
- Understandable code.
- Real deployment.
- Actual user feedback.

The architecture should support the product, not become the product.

**Rally's goal is to help people find the right team and successfully build something together.**

Every major technical decision should serve that goal.
