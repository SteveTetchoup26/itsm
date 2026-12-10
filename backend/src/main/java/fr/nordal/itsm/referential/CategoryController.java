package fr.nordal.itsm.referential;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Categories offered when opening a ticket: any authenticated user may read them. */
@RestController
@RequestMapping("/api/v1/categories")
class CategoryController {

    private final CategoryRepository categoryRepository;

    CategoryController(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @GetMapping
    List<CategoryResponse> activeCategories() {
        return categoryRepository.activeTree();
    }
}
