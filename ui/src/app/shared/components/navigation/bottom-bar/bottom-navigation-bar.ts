import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from "@angular/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ArrayIncludes } from "src/app/shared/pipe/array-includes/array-includes";
import { RouteService } from "src/app/shared/service/route/route.service";
import { NavigationLabelLineComponent } from "../label-line/label-line";
import { NavigationService } from "../service/navigation.service";
import { NavigationTree } from "../shared";

@Component({
    selector: "oe-bottom-navigation-bar",
    templateUrl: "./bottom-navigation-bar.html",
    styleUrl: "./bottom-navigation-bar.scss",
    imports: [CommonUiModule, ArrayIncludes, NavigationLabelLineComponent],
    changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BottomNavigationBarComponent {
    private readonly navigationService = inject(NavigationService);
    private readonly routeService = inject(RouteService);
    private readonly isAllowed = computed(
        () => this.navigationService.position() === "bottom" && this.tabs().length > 0,
    );
    private readonly tabs = signal<NavigationTree[]>([]);

    private readonly currentUrl = computed<string[]>(() => {
        return this.routeService.getCurrentUrlRouteSegments();
    });

    constructor() {
        effect(() => {
            const tree = this.navigationService.navigationTree();

            if (tree == null) {
                untracked(() => this.tabs.set([]));
                return;
            }

            untracked(() => this.tabs.set(tree.getChildren()));
        });
    }
}
