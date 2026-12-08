import { Component, input } from '@angular/core';

// One page for every error. Unstyled on purpose: design it with .error-page, .error-code in theme.css.
// Messages are fixed text; never show error details, stack traces or the requested URL here.
@Component({
  selector: 'error-page',
  template: `
    <main id="content" class="page error-page">
      <p class="error-code">{{ code() }}</p>
      <h1>{{ title() }}</h1>
      <p>{{ message() }}</p>
      <p><a href="/">Back to the home page</a></p>
    </main>
  `,
})
export class ErrorPage {
  readonly code = input.required<number>();
  readonly title = input.required<string>();
  readonly message = input.required<string>();
}
