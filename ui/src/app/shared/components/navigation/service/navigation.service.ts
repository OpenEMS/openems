import { Directive, effect, inject, Injector, signal, untracked, WritableSignal } from "@angular/core";
import { Router } from "@angular/router";
import { GestureController } from "@ionic/angular";
import { TranslateService } from "@ngx-translate/core";
import { SharedEssModes } from "src/app/edge/live/common/storage/shared/ess-mode";
import { PlatFormService } from "src/app/platform.service";
import { JsonRpcUtils } from "src/app/shared/jsonrpc/jsonrpcutils";
import { User } from "src/app/shared/jsonrpc/shared";
import { RouteService } from "src/app/shared/service/route/route.service";
import { UserService } from "src/app/shared/service/user.service";
import { TEnumKeys, TMutable } from "src/app/shared/type/utility";
import { Icon, WidgetClass } from "src/app/shared/type/widget";
import { Widgets } from "src/app/shared/type/widgets";
import { Edge, EdgeConfig, Service } from "../../../shared";
import { ArrayUtils } from "../../../utils/array/array.utils";
import { AssertionUtils } from "../../../utils/assertions/assertions.utils";
import { SharedFavorite } from "../favorite/shared/shared";
import { NavigationConstants, NavigationId, NavigationTree } from "../shared";

/** Service for managing routing and navigation tree state */
@Directive()
export class NavigationService {
    public navigationTree: WritableSignal<NavigationTree | null> = signal(null);
    public currentNode: WritableSignal<NavigationTree | null> = signal(null);
    public position: WritableSignal<"left" | "bottom" | "disabled" | null> = signal(null);
    public headerOptions: WritableSignal<{ showBackButton: boolean }> = signal({
        showBackButton: false,
    });

    /** @todo Refactor to be moved to action when navigated */
    public headerTitle: WritableSignal<{
        text: string | null;
        useCiFont?: boolean;
        /** Shown in front of the text; rendered in the header text color */
        icon?: Pick<Icon, "name"> | null;
    }> = signal({
        text: null,
        useCiFont: false,
    });

    private readonly platFormService = inject(PlatFormService);
    private isInitialized = signal<boolean>(false);
    private readonly gestureCtrl = inject(GestureController);
    private readonly injector = inject(Injector);

    constructor(
        private service: Service,
        private userService: UserService,
        private routeService: RouteService,
        private router: Router,
        translate: TranslateService,
    ) {
        this.setGestures();

        effect(() => {
            const _currentUrl = this.routeService.currentUrl();
            this.setActiveNavigationTreeNode(
                _currentUrl,
                untracked(() => this.navigationTree()),
            );
        });

        effect(async () => {
            const currentUser = userService.currentUser();

            /** Dont trigger rebuild on route change */
            const _currentUrl = untracked(() => this.routeService.currentUrl());
            const currentEdge = await this.service.currentEdge();

            if (currentUser === null || currentEdge === null) {
                untracked(() => {
                    this.navigationTree.set(null);
                    this.currentNode.set(null);
                });
                return;
            }

            untracked(() => {
                currentEdge?.getFirstValidConfig(service.websocket).then(async (config: EdgeConfig) => {
                    this.updateNavigationNodes(
                        untracked(() => this.routeService.currentUrl()) ?? _currentUrl,
                        currentEdge,
                        translate,
                    );
                });
            });
        });
    }

    /** Checks if new navigation is used */
    public static isNewNavigation(user: User | null, config: EdgeConfig | null) {
        return (user && user.getUseNewUIFromSettings()) || NavigationService.forceNewNavigation(config);
    }

    public static forceNewNavigation(config: EdgeConfig | null): boolean {
        if (config == null) {
            return false;
        }

        if (SharedEssModes.getActiveSingleController(config) != null) {
            return true;
        }

        // Check for writable Heat components
        if (NavigationService.hasWritableHeatComponents(config)) {
            return true;
        }

        // If edgeconfig includes this factories, user gets forced to use new ui navigation
        return config.hasFactories([
            "Evse.Controller.Single",
            "System.Fenecon.Industrial.Xl",
            "System.Fenecon.Industrial.L",
            "System.Fenecon.Industrial.M",
            "System.Fenecon.Industrial.S",
            "Scheduler.JSCalendar",
        ]);
    }

    /**
     * Converts a relative {@link NavigationTree.routerLink routerLink} to absolute from root node.
     *
     * @remarks
     *   ⚠️ Performance warning: This method uses recursion and may be computationally expensive for large or deeply
     *   nested inputs. Use with caution and avoid calling it unnecessarily.
     * @param tree The tree
     * @returns A tree with absolute {@link NavigationTree.routerLink routerLinks}
     */
    public static convertRelativeToAbsoluteLink(tree: NavigationTree | null): NavigationTree | null {
        /**
         * Builds the absolute link from root node to current node
         *
         * @param node The current node
         * @returns A update navigation tree
         */
        function buildAbsoluteLink(node: NavigationTree): NavigationTree {
            const segments: (string | null)[] = [];
            const current: NavigationTree | null = node;
            const parentBase = current?.parent?.routerLink?.baseString?.replace(/^\/+|\/+$/g, "") ?? "";
            const nodeBase = node.routerLink.baseString.replace(/^\/+|\/+$/g, "");
            if (parentBase !== "" && (nodeBase === parentBase || nodeBase.startsWith(parentBase + "/"))) {
                return node;
            }

            segments.unshift(current.routerLink.baseString);
            segments.unshift(current?.parent?.routerLink.baseString ?? null);

            const routerLink = segments
                .filter((el) => el != null)
                .join("/")
                .replace(/\/+/g, "/");
            node.routerLink.baseString = routerLink;
            return node;
        }

        /**
         * Traverses through the navigation tree
         *
         * @param node The current node
         */
        function traverse(node: NavigationTree | null): void {
            if (node == null) {
                return;
            }

            node.routerLink.baseString = buildAbsoluteLink(node).routerLink.baseString;

            if (node.children) {
                for (const child of node.children) {
                    traverse(child);
                }
            }
        }

        traverse(tree);
        return tree;
    }

    /**
     * Creates a navigation Tree
     *
     * @param components The edgeconfig components
     * @param factories The edgeconfig factories
     * @param edge The current edge
     * @param translate The translate service
     * @returns A navigationTree
     */
    public static createNavigationTree(
        translate: TranslateService,
        edge: Edge,
        service: Service,
        user: User | null,
    ): NavigationTree | null {
        if (edge == null || user == null) {
            return null;
        }

        let navigationTree: NavigationTree | null = edge.createNavigationTree(translate, edge, service, user);

        navigationTree = navigationTree.setParentRecursively();
        navigationTree.reorderByShowOrder(navigationTree);

        navigationTree = NavigationTree.of(NavigationService.convertRelativeToAbsoluteLink(navigationTree));

        if (navigationTree == null) {
            return null;
        }

        const favoriteChildren = SharedFavorite.getFixedRouteChildren(edge, navigationTree, translate);
        const favoritesNode = navigationTree.children.find((el) => el.id === NavigationId.FAVORITES);
        if (favoritesNode != null) {
            favoritesNode.children = favoriteChildren;
        }
        return navigationTree;
    }

    /**
     * Checks if the configuration contains writable Heat.Askoma or Heat.MyPv components.
     *
     * @param config The EdgeConfig to check
     * @returns True if at least one writable Heat component is found (readOnly: false)
     */
    private static hasWritableHeatComponents(config: EdgeConfig): boolean {
        const heatComponents = Object.values(config.components).filter(
            (component) => component.factoryId === "Heat.Askoma" || component.factoryId === "Heat.MyPv",
        );

        return heatComponents.some((component) => {
            const readOnly = component.properties["readOnly"];
            return readOnly === false || readOnly === "false";
        });
    }

    private static matchesNavigationUrl(node: NavigationTree, url: string): boolean {
        const urlSegments = url.split("/").filter(Boolean);
        const linkSegments = node.routerLink.baseString.split("/").filter(Boolean);

        if (linkSegments.length === 0 || urlSegments.length < linkSegments.length) {
            return false;
        }

        const offset = urlSegments.length - linkSegments.length;
        return linkSegments.every((segment, index) => urlSegments[offset + index] === segment);
    }

    private static findNavigationIdInCandidates(
        candidates: NavigationTree[] | null,
        url: string,
        excludedNode?: NavigationTree,
    ): NavigationTree | null {
        for (const candidate of candidates ?? []) {
            if (excludedNode != null && candidate === excludedNode) {
                continue;
            }

            const result = NavigationService.getNavigationId(candidate, url, false);
            if (result != null) {
                return result;
            }
        }

        return null;
    }

    private static getNavigationId(
        tree: NavigationTree | null,
        url: string | null,
        searchParent = true,
    ): NavigationTree | null {
        if (tree == null || url == null) {
            return null;
        }
        const navigationTree = NavigationTree.of(tree);
        if (navigationTree == null) {
            return null;
        }

        const childMatch = NavigationService.findNavigationIdInCandidates(navigationTree.getChildren(), url);
        if (childMatch != null) {
            return childMatch;
        }

        // Prefer the deepest matching node over a parent/group match.
        if (NavigationService.matchesNavigationUrl(navigationTree, url)) {
            return navigationTree;
        }

        if (!searchParent || navigationTree.parent == null) {
            return null;
        }

        const parent = NavigationTree.of(navigationTree.parent);
        if (parent == null) {
            return null;
        }

        return NavigationService.findNavigationIdInCandidates(parent.getChildren(), url, navigationTree);
    }

    /**
     * Shows a static (non-alias) page title in the app header.
     *
     * @param text The translated title, or null to remove it
     */
    public setHeaderTitle(text: string | null): void {
        this.headerTitle.set(text == null ? { text: null } : { text: text, useCiFont: true });
    }

    /**
     * Updates the navigation nodes
     *
     * @param config The edge config
     * @param currentEdge The current edge
     * @param translate The translate service
     * @param currentUrl The current url
     */
    public async updateNavigationNodes(currentUrl: string | null, edge: Edge, translate: TranslateService) {
        const navigationTree = NavigationService.createNavigationTree(
            translate,
            edge,
            this.service,
            untracked(() => this.userService.currentUser()),
        );

        if (navigationTree == null) {
            this.navigationTree.set(null);
            return;
        }

        this.executeNavigationCallbacks(navigationTree);
        this.navigationTree.set(navigationTree);

        await this.initNavigation(
            currentUrl,
            untracked(() => this.navigationTree()),
        );
    }

    /**
     * Navigates to passed link
     *
     * @param link The link segment to navigate to
     * @returns
     */
    public async navigateTo(link: NavigationTree): Promise<void> {
        const currentUrl = this.routeService.currentUrl();
        AssertionUtils.assertIsDefined(currentUrl);

        if (link.customLink != null) {
            this.router.navigate(
                [link.customLink],
                link.routerLink.queryParams ? { queryParams: link.routerLink.queryParams } : undefined,
            );
            return;
        }

        const currentSegments = currentUrl.split(/[?]/, 1)[0].split("/").filter(Boolean);

        const newSegments = link.routerLink.baseString.split("/").filter(Boolean);

        // Navigate backward
        if (
            ArrayUtils.containsAll({
                strings: currentSegments,
                arr: newSegments,
            })
        ) {
            const prevRoute = this.routeService.getPrevRoute(currentSegments, link.routerLink.baseString);
            await this.router.navigate(prevRoute);
            return;
        }

        const startIndex = currentSegments.findIndex((segment) => newSegments.includes(segment));

        const newRoute = startIndex >= 0 ? [...currentSegments.slice(0, startIndex), ...newSegments] : newSegments;
        // Navigate forward
        await this.router.navigate(
            ["/", ...newRoute],
            link.routerLink.queryParams ? { queryParams: link.routerLink.queryParams } : undefined,
        );
    }

    /**
     * Navigates to the absolute navigation node with the given ID.
     *
     * @param id The navigation node ID to navigate to
     * @returns A promise that resolves after navigation, or immediately if no matching node exists
     */
    public async navigateAbsoluteById(id: NavigationTree["id"]): Promise<void> {
        const node = this.navigationTree()
            ?.getAbsoluteNavigations()
            .find((navigation) => navigation.id === id);
        if (node === undefined) {
            return;
        }

        await this.navigateAbsolute(node);
    }

    /**
     * Navigates to passed link absolutely.
     *
     * @param link The link segment to navigate to
     * @returns
     */
    public async navigateAbsolute(link: NavigationTree): Promise<void> {
        if (link.customLink != null) {
            this.router.navigate(
                [link.customLink],
                link.routerLink.queryParams
                    ? { queryParams: link.routerLink.queryParams, replaceUrl: true }
                    : undefined,
            );
            return;
        }
        const newSegments = [...link.routerLink.baseString.split("/")];
        const currentNavigationNode = NavigationService.getNavigationId(
            untracked(() => this.navigationTree()),
            link.routerLink.baseString,
        );

        if (!currentNavigationNode) {
            return Promise.reject(new Error("Navigation node not found"));
        }

        // Navigate forward
        this.router.navigate(newSegments, {
            queryParams: link.routerLink.queryParams ?? {},
            replaceUrl: true,
        });
    }

    /**
     * Gets the widgets to build live and history view
     *
     * @param widgets The current widgets list
     * @param user The current user
     * @param edge The current edge
     * @returns A new list with widgets
     */
    public async getWidgets(widgets: Widgets, user: User | null, edge: Edge): Promise<Widgets> {
        const config = await edge.getFirstValidConfig(this.service.websocket);
        const isNewNavigation = NavigationService.isNewNavigation(user, config);
        if (isNewNavigation === false) {
            return widgets;
        }

        const newWidgets: TMutable<Widgets> = { ...widgets };
        newWidgets.classes = ArrayUtils.removeMatching<TEnumKeys<typeof WidgetClass>[]>(
            widgets.classes,
            NavigationConstants.newClasses,
        );
        newWidgets.list =
            widgets.list?.filter((listItem) => NavigationConstants.newWidgets.every((name) => name != listItem.name)) ??
            null;
        return newWidgets;
    }

    public getIsInitialized() {
        return this.isInitialized();
    }

    /**
     * Finds the active node from a passed url.
     *
     * @param nodes The nodes
     * @param currentUrl The current url
     * @returns A navigation tree if currentUrl segments are found in nodes
     */
    public findActiveNavigationTreeNode(node: NavigationTree | null, currentUrl: string | null): NavigationTree | null {
        const cleanedCurrentUrl = currentUrl?.split("?")?.[0] ?? null;

        const _nodes = NavigationTree.of(node);
        const flattenedNavigationTree: NavigationTree | null = _nodes;
        const currentNavigationNode = NavigationService.getNavigationId(
            flattenedNavigationTree as NavigationTree,
            cleanedCurrentUrl,
        );

        if (!currentNavigationNode) {
            return null;
        }
        return currentNavigationNode;
    }

    private notifyNavigationTreeChanged(): void {
        this.navigationTree.update((currentTree) => (currentTree == null ? null : NavigationTree.of(currentTree)));
    }

    private executeNavigationCallbacks(tree: NavigationTree): void {
        this.executeCallbacksInSubtree(tree);
    }

    /**
     * Executes callbacks for the given node and all of its descendants. Refreshes the navigation tree when an
     * asynchronous callback resolves.
     *
     * @param node The root node of the subtree to process.
     */
    private executeCallbacksInSubtree(node: NavigationTree | null): void {
        if (node == null) {
            return;
        }

        const callbackResult = node.callback?.(this.injector);
        if (callbackResult != null) {
            callbackResult.then(() => this.notifyNavigationTreeChanged());
        }

        for (const child of node.children ?? []) {
            this.executeCallbacksInSubtree(child);
        }
    }

    /**
     * Initializes the navigation service
     *
     * @param currentUrl The current url
     * @param navigationTree The navigation tree
     */
    private async initNavigation(currentUrl: string | null, navigationTree: NavigationTree | null) {
        const favoritesFallback = this.getMissingFavoritesFallback(currentUrl, navigationTree);
        if (favoritesFallback != null) {
            const [err] = await JsonRpcUtils.handle(this.navigateAbsolute(favoritesFallback));
            if (err) {
                return;
            }
            this.setActiveNavigationTreeNode(favoritesFallback.routerLink.baseString, navigationTree);
        } else {
            this.setActiveNavigationTreeNode(currentUrl, navigationTree);
        }
        this.setPosition();
        this.isInitialized.set(true);
    }

    private getMissingFavoritesFallback(
        currentUrl: string | null,
        navigationTree: NavigationTree | null,
    ): NavigationTree | null {
        if (currentUrl == null || navigationTree == null) {
            return null;
        }
        if (this.findActiveNavigationTreeNode(navigationTree, currentUrl) != null) {
            return null;
        }

        const favoritesNode = NavigationTree.findById(navigationTree, NavigationId.FAVORITES);
        if (favoritesNode == null) {
            return null;
        }

        const currentSegments = currentUrl.split(/[?#]/, 1)[0].split("/").filter(Boolean);
        const favoritesSegments = favoritesNode.routerLink.baseString.split("/").filter(Boolean);
        const isFavoritesSubRoute =
            currentSegments.length > favoritesSegments.length &&
            favoritesSegments.every((segment, index) => currentSegments[index] === segment);

        return isFavoritesSubRoute ? favoritesNode : null;
    }

    /**
     * Sets the active node based on the current URL and navigation tree nodes.
     *
     * @param currentUrl The current URL
     * @param navigationTree The navigationTree
     */
    private setActiveNavigationTreeNode(currentUrl: string | null, navigationTree: NavigationTree | null) {
        const activeNode = this.findActiveNavigationTreeNode(navigationTree, currentUrl);
        this.headerOptions.set({ showBackButton: activeNode == null });
        this.currentNode.set(NavigationTree.of(activeNode));

        if (activeNode?.parent == null) {
            this.position.set("disabled");
        } else {
            this.setPosition();
        }
    }

    /**
     * Sets the navigation position
     *
     * - Bottom: action sheet navigation
     * - Left: side menu navigation
     * - Disabled: not visible
     */
    private async setPosition() {
        const user = untracked(() => this.userService.currentUser());
        const edge = untracked(() => this.service.currentEdge());
        const config = await untracked(() => edge?.getFirstValidConfig(this.service.websocket));
        if (untracked(() => this.currentNode()?.parent == null)) {
            this.position.set("disabled");
            return;
        }
        if (edge != null && NavigationService.isNewNavigation(user, config)) {
            const device = this.platFormService.getDevice();
            this.position.set(device.isSmartphone() ? "bottom" : "left");
        } else {
            this.position.set("disabled");
        }
    }

    /** Sets the gestures for the navigation service. */
    private setGestures() {
        if (this.position() !== "bottom") {
            return;
        }

        const gesture = this.gestureCtrl.create({
            el: document.body,
            gestureName: "global-swipe-back",

            /** Handle custom swipe back gesture */
            onEnd: () => {
                const currentNode = this.currentNode();
                const parent = currentNode?.parent ?? null;
                if (parent != null) {
                    this.navigateAbsolute(parent);
                }
            },
        });

        gesture.enable();
    }
}
