import { ChangeDetectionStrategy, Component, computed, ElementRef, EventEmitter, input, Input, Output, Renderer2, } from "@angular/core";
import { toObservable, toSignal } from "@angular/core/rxjs-interop";
import { FormGroup } from "@angular/forms";
import { ModalController } from "@ionic/angular";
import { of, switchMap } from "rxjs";
import { EdgeConfig, Service } from "../../../shared";
import { FormUtils } from "../../../utils/form/form.utils";
import { HelpButtonComponent } from "../../modal/help-button/help-button";
import { NavigationService } from "../service/navigation.service";

export enum Status {
    SUCCESS,
    ERROR,
    PENDING,
}

/** Always use conditionally rendering, this component doesnt wait for async events to be resolved first */
@Component({
    selector: "oe-navigation-view",
    templateUrl: "./navigation-view.html",
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [
        `
            :host {
                height: 100%;
                font-size: 0.9em;

                ion-grid {
                    display: inline !important;
                }
                .floating-btn {
                    position: fixed;
                    right: 10%;
                }
            }
            .floating-btn {
                position: fixed;
                right: 5%;
            }
        `,
    ],
    standalone: false,
})
export class NavigationPageComponent {
    @Output() public emitForm: EventEmitter<FormGroup | null> = new EventEmitter();
    @Input() protected component: EdgeConfig.Component | null = null;
    protected formGroup = input<FormGroup | null>(null);
    protected helpKey = input<HelpButtonComponent["key"]>();
    protected forceFavorite = input<boolean>(false);

    /** Only the outermost navigation view shows a back button, so that at most one exists in the DOM */
    protected showBackButton: boolean = true;

    protected readonly showSubmitButton = computed(() => {
        this.formValueChanges();
        const fg = this.formGroup();
        return fg != null && FormUtils.hasDirtyNonIgnoredControls(fg);
    });

    private readonly formValueChanges = toSignal(
        toObservable(this.formGroup).pipe(switchMap((fg) => fg?.valueChanges ?? of(null))),
        { initialValue: null },
    );

    constructor(
        public modalController: ModalController,
        protected service: Service,
        protected navigationService: NavigationService,
        private el: ElementRef,
        private renderer: Renderer2,
    ) {
        const hostElement = el.nativeElement;
        this.renderer.addClass(hostElement, "ion-page");
        this.showBackButton = hostElement.parentElement?.closest("oe-navigation-view") == null;
    }
    // Changes applied together
    public applyChanges() {
        this.emitForm.emit(this.formGroup() ?? null);
        return;
    }
}
