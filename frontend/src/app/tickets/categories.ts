import { httpResource } from '@angular/common/http';
import { Injectable } from '@angular/core';

/** Response of GET /api/v1/categories: active root categories and their subcategories. */
export interface Category {
  id: number;
  code: string;
  label: string;
  defaultGroup: SupportGroup;
  subcategories: Category[];
}

export interface SupportGroup {
  id: number;
  code: string;
  label: string;
}

/** The referential, loaded once and shared by the screens. */
@Injectable({ providedIn: 'root' })
export class CategoryStore {
  readonly categories = httpResource<Category[]>(() => '/api/v1/categories', { defaultValue: [] });
}

/** "Matériel › Poste de travail", or null for a category that is no longer active. */
export function categoryPath(categories: Category[], id: number): string | null {
  for (const root of categories) {
    const sub = root.subcategories.find((candidate) => candidate.id === id);
    if (sub) {
      return `${root.label} › ${sub.label}`;
    }
  }
  return null;
}

/** The label of a support group, found among the default groups of the categories. */
export function groupLabel(categories: Category[], id: number): string | null {
  for (const category of categories.flatMap((root) => [root, ...root.subcategories])) {
    if (category.defaultGroup.id === id) {
      return category.defaultGroup.label;
    }
  }
  return null;
}
