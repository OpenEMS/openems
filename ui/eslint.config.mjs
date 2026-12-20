import angularTemplate from "@angular-eslint/eslint-plugin-template";
import angularTemplateParser from "@angular-eslint/template-parser";
import tseslint from "typescript-eslint";
import stylistic from "@stylistic/eslint-plugin";
import checkFile from "eslint-plugin-check-file";
import importPlugin from "eslint-plugin-import-x";
import unusedImports from "eslint-plugin-unused-imports";
import globals from "globals";
import angular from "angular-eslint";
import { defineConfig } from "eslint/config";
import { createTypeScriptImportResolver } from "eslint-import-resolver-typescript";
import tourTarget from "./eslint-rules/tour-target.mjs";

export default defineConfig([
    {
        ignores: ["projects/**/*"],
    },
    ...tseslint.configs.recommended,
    ...angular.configs.tsRecommended,
    {
        ...importPlugin.flatConfigs.recommended,
        files: ["**/*.ts"],
    },
    {
        files: ["**/*.ts"],
        plugins: {
            "unused-imports": unusedImports,
            "@stylistic": stylistic,
            "check-file": checkFile,
        },

        languageOptions: {
            globals: {
                ...globals.browser,
                ...globals.node,
                ...globals.jest,
            },
            ecmaVersion: 5,
            sourceType: "commonjs",
            parserOptions: {
                projectService: true,
                tsconfigRootDir: import.meta.dirname,
            },
        },
        rules: {
            "@angular-eslint/directive-selector": [
                "error",
                {
                    type: "attribute",
                    prefix: ["app", "oe", "ngVar", "ngDomChange"],
                    style: "camelCase",
                },
            ],
            "@angular-eslint/use-lifecycle-interface": ["error"],

            "@angular-eslint/prefer-inject": "off",
            // Deactivated for angular migration purposes
            "@angular-eslint/prefer-on-push-component-change-detection": "off",
            "@angular-eslint/prefer-standalone": "off",

            // TODO reapply this rule
            // "@angular-eslint/template/accessibility-interactive-supports-focus": "error"
            "@stylistic/eol-last": "error",
            "@stylistic/no-multiple-empty-lines": ["error", { max: 2, maxEOF: 1, maxBOF: 0 }],
            "@stylistic/no-trailing-spaces": "error",
            "@stylistic/quote-props": ["warn", "as-needed"],
            "@stylistic/quotes": [
                "error",
                "double",
                {
                    avoidEscape: true,
                },
            ],
            "@stylistic/semi": "error",
            "@typescript-eslint/explicit-member-accessibility": [
                "error",
                {
                    accessibility: "explicit",
                    overrides: {
                        accessors: "off",
                        constructors: "off",
                        methods: "off",
                        properties: "explicit",
                        parameterProperties: "off",
                    },
                },
            ],
            "@typescript-eslint/member-ordering": "error",
            "@typescript-eslint/no-empty-object-type": "off",
            "@typescript-eslint/no-explicit-any": 0,
            "@typescript-eslint/no-namespace": 0,
            "@typescript-eslint/no-restricted-types": 0,
            "@typescript-eslint/no-unused-expressions": "off",
            "@typescript-eslint/no-unused-vars": [
                "error",
                {
                    args: "none",
                    ignoreRestSiblings: true,
                    varsIgnorePattern: "^_",
                },
            ],
            "check-file/filename-naming-convention": [
                "off",
                {
                    "**/*.{ts}": "KEBAB_CASE",
                },
            ],
            curly: "error",
            "import-x/order": [
                "error",
                {
                    groups: ["builtin", "external", "internal", "parent", "sibling", "index"],
                    alphabetize: {
                        order: "asc",
                        caseInsensitive: true,
                    },
                },
            ],
            "no-else-return": ["error", { allowElseIf: false }],
            "no-nested-ternary": "error",
            "no-restricted-syntax": [
                "error",
                {
                    selector: "CallExpression[callee.name='fdescribe']",
                    message: "Using 'fdescribe' is not allowed.",
                },
                {
                    selector: "CallExpression[callee.name='xdescribe']",
                    message: "Using 'xdescribe' is not allowed.",
                },
                {
                    selector: "TSModuleDeclaration[kind='namespace'] > TSModuleBlock > VariableDeclaration[kind='let']",
                    message: "Use const instead of let for namespace-level variables.",
                },
                {
                    selector: "TSModuleDeclaration[kind='namespace'] > TSModuleBlock > VariableDeclaration[kind='var']",
                    message: "Do not use var for namespace-level variables.",
                },
                {
                    selector: "Program > VariableDeclaration:has(NewExpression)",
                    message: "Do not create class instances at module scope.",
                },
                {
                    selector: "DebuggerStatement",
                    message: "Using 'debugger' is not allowed.",
                },
                {
                    selector: "MethodDefinition[key.name=/^ionView/]",
                    message: "Ionic lifecycle methods are not allowed. Use Angular lifecycle hooks instead.",
                },
                {
                    selector: "ClassProperty[key.name=/^ionView/]",
                    message: "Ionic lifecycle methods are not allowed. Use Angular lifecycle hooks instead.",
                },
            ],
            "no-unused-vars": "off",
            "unused-imports/no-unused-imports": "error",
        },
        settings: {
            "import-x/resolver-next": [createTypeScriptImportResolver({ project: "./tsconfig.json" })],
        },
    },
    {
        files: ["*.component.ts", "*.service.ts", "*.module.ts"],
        plugins: {
            "check-file": checkFile,
        },
        rules: {
            "check-file/filename-naming-convention": "off",
        },
    },
    {
        files: ["**/*.html"],
        languageOptions: {
            parser: angularTemplateParser,
        },
        plugins: {
            "@angular-eslint/template": angularTemplate,
        },
        rules: {
            "@angular-eslint/template/click-events-have-key-events": "error",
            "@angular-eslint/template/mouse-events-have-key-events": "error",
            "@angular-eslint/template/no-autofocus": "error",
            "@angular-eslint/template/no-positive-tabindex": "error",
        },
    },
    {
        files: ["src/app/**/*.ts", "src/app/**/*.html", "src/themes/**/*.ts"],
        ignores: ["**/*.spec.ts"],
        plugins: {
            tour: tourTarget,
        },
        rules: {
            "tour/unique-tour-target": "error",
        },
    },
]);
