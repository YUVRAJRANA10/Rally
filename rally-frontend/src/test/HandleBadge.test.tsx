import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';
import { BuilderIdentityLink, HandleBadge } from '../components/HandleBadge';

describe('HandleBadge and BuilderIdentityLink', () => {
  it('renders @username and copies it to clipboard with confirmation feedback', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText },
    });

    render(<HandleBadge username="yuvraj-singh" />);

    expect(screen.getByText('@yuvraj-singh')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Copy @yuvraj-singh' }));

    await waitFor(() => {
      expect(writeText).toHaveBeenCalledWith('@yuvraj-singh');
    });
    expect(await screen.findByText('Copied')).toBeInTheDocument();
  });

  it('renders BuilderIdentityLink with profile URL and optional handle suffix', () => {
    render(
      <MemoryRouter>
        <div>
          <BuilderIdentityLink
            userId="user-1"
            displayName="Yuvraj Singh"
            username="yuvraj-singh"
          />
          <BuilderIdentityLink userId="user-2" displayName="Alex Rivera" username={null} />
        </div>
      </MemoryRouter>
    );

    const firstLink = screen.getByRole('link', { name: 'Yuvraj Singh' });
    expect(firstLink).toHaveAttribute('href', '/builders/user-1');
    expect(screen.getByText('@yuvraj-singh')).toBeInTheDocument();

    const secondLink = screen.getByRole('link', { name: 'Alex Rivera' });
    expect(secondLink).toHaveAttribute('href', '/builders/user-2');
  });
});
