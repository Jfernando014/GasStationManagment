import { Component, effect, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { formatStatistics, WEEKDAYS } from '../../../shared/helpers/sales-statistics.helpers';
import { SalesScenario } from '../../../shared/models/dtos/sales-statistics.dto';
import { StatisticsWorkspace } from '../statistics-workspace';

@Component({ selector: 'app-statistics-scenarios', standalone: true, imports: [FormsModule, ActionButtonDirective],
  templateUrl: './scenarios.component.html', styleUrls: ['../statistics.css', './scenarios.component.css'] })
export class ScenariosComponent {
  readonly workspace = inject(StatisticsWorkspace);
  readonly days = WEEKDAYS;
  readonly format = formatStatistics;
  first: SalesScenario = { dayOfWeek: 'FRIDAY', journey: 'DAY', dayType: 'ALL' };
  second: SalesScenario = { dayOfWeek: 'SUNDAY', journey: 'NIGHT', dayType: 'ALL' };
  readonly scenarios = [this.first, this.second];
  constructor() {
    effect(() => {
      if (this.workspace.source() === 'explicit') {
        this.first.dayType = 'ALL';
        this.second.dayType = 'ALL';
      }
    });
  }
}
