import { Component } from 'react';
import type { ErrorInfo, ReactNode } from 'react';

interface State {
  hasError: boolean;
}

/** FR-207: a render failure shows a recoverable page instead of a blank screen. */
export class ErrorBoundary extends Component<{ children: ReactNode }, State> {
  state: State = { hasError: false };

  static getDerivedStateFromError(): State {
    return { hasError: true };
  }

  componentDidCatch(error: Error, info: ErrorInfo): void {
    console.error('Unhandled render error', error, info.componentStack);
  }

  render(): ReactNode {
    if (this.state.hasError) {
      return (
        <div className="page">
          <h1>Something went wrong</h1>
          <p>The page could not be displayed. You can reload it or return to the home page.</p>
          <p>
            <button type="button" onClick={() => window.location.reload()}>
              Reload the page
            </button>{' '}
            <a href="/">Go to the home page</a>
          </p>
        </div>
      );
    }
    return this.props.children;
  }
}
