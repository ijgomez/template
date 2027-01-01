import type { Meta, StoryObj } from '@storybook/angular-vite';
import { expect, userEvent, within } from 'storybook/test';
import { Component } from '@angular/core';
import { of } from 'rxjs';
import { fetchAllPages } from './fetch-all-pages';

/** Arnés que ejecuta fetchAllPages sobre un endpoint simulado de 3 páginas. */
@Component({
  selector: 'tp-fetch-all-pages-harness',
  standalone: true,
  template: `
    <button type="button" data-testid="run-fetch-all" (click)="run()">Run</button>
    <span data-testid="fetch-all-result">{{ result }}</span>
  `,
})
class FetchAllPagesHarnessComponent {
  result = '';

  run(): void {
    const totalPages = 3;
    fetchAllPages<number>(
      (page, size) =>
        of({
          content: [page * 2, page * 2 + 1],
          page: { size, number: page, totalElements: 6, totalPages },
        }),
      2,
    ).subscribe((rows) => (this.result = rows.join(',')));
  }
}

const meta: Meta<FetchAllPagesHarnessComponent> = {
  title: 'Core/FetchAllPagesHarness',
  component: FetchAllPagesHarnessComponent,
};
export default meta;

export const Default: StoryObj<FetchAllPagesHarnessComponent> = {
  play: async ({ canvasElement }) => {
    const canvas = within(canvasElement);
    await userEvent.click(canvas.getByTestId('run-fetch-all'));
    await expect(canvas.getByTestId('fetch-all-result')).toHaveTextContent('0,1,2,3,4,5');
  },
};
