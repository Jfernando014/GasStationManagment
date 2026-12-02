import { Component, computed, input } from '@angular/core';
import { coverageSummary, performanceDate } from '../helpers/performance-display';

@Component({
  selector: 'app-performance-coverage',
  standalone: true,
  styleUrl: '../pages/performance-page.component.css',
  template: `
    @if (groups().length) {
      <details class="performance-detail">
        <summary>Cobertura · {{ days().length }} {{ days().length === 1 ? 'fecha' : 'fechas' }}</summary>
        <dl class="coverage-grid">
          @for (group of groups(); track group.status) {
            <div>
              <dt>{{ group.label }}</dt><dd>{{ group.count }}</dd>
              <dd class="coverage-ranges">
                @for (range of group.ranges.slice(0, 6); track range.from) {
                  <span>{{ date(range.from) }}@if (range.from !== range.to) { – {{ date(range.to) }} }</span>
                }
                @if (group.ranges.length > 6) { <small>+{{ group.ranges.length - 6 }} intervalos en el XLSX</small> }
              </dd>
            </div>
          }
        </dl>
      </details>
    }
  `
})
export class PerformanceCoverageComponent {
  readonly days = input.required<ReadonlyArray<{ date: string; status: string }>>();
  protected readonly groups = computed(() => coverageSummary(this.days()));
  protected readonly date = performanceDate;
}
