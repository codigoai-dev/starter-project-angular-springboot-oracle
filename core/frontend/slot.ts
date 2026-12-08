// A named spot that features fill: <app-slot name="task.aside" [inputs]="{ taskId: 1 }" />.
// Renders nothing when no enabled feature uses it.
import { NgComponentOutlet } from '@angular/common';
import { Component, computed, inject, InjectionToken, input, type Type } from '@angular/core';

export const SLOTS = new InjectionToken<Record<string, Type<unknown>[]>>('slots', { factory: () => ({}) });

@Component({
  selector: 'app-slot',
  imports: [NgComponentOutlet],
  template: `@for (part of parts(); track $index) { <ng-container *ngComponentOutlet="part; inputs: inputs()" /> }`,
})
export class Slot {
  readonly name = input.required<string>();
  readonly inputs = input<Record<string, unknown>>({});
  private readonly slots = inject(SLOTS);
  protected readonly parts = computed(() => this.slots[this.name()] ?? []);
}
