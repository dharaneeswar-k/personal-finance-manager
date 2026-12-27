package app.money;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import java.util.Set;
import org.springframework.web.bind.annotation.RestController;

/** Keeps the shape described in docs/14-architecture.md. */
@AnalyzeClasses(packages = "app.money", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {
    /** An account's balance is its entries, and an entry has an account and a category. These three belong together. */
    private static final Set<String> LEDGER = Set.of("account", "category", "transaction");

    @ArchTest
    static final ArchRule moneyRulesArePlainJava = classes().that().resideInAPackage("app.money.rules..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "app.money.rules..");

    @ArchTest
    static final ArchRule moneyIsNeverAFraction = noFields().that().haveNameMatching("(?i).*(paise|amount|balance|limit|spent).*")
            .should().haveRawType(double.class).orShould().haveRawType(float.class).orShould().haveRawType(Double.class).orShould().haveRawType(Float.class);

    @ArchTest
    static final ArchRule nothingCallsAController = noClasses().should().dependOnClassesThat().areAnnotatedWith(RestController.class);

    @ArchTest
    static final ArchRule nothingNeedsTheTestHelpers = noClasses().that().resideOutsideOfPackage("app.money.testing..")
            .should().dependOnClassesThat().resideInAPackage("app.money.testing..");

    @ArchTest
    static final ArchRule partsDoNotGoInCircles = slices().assignedFrom(new SliceAssignment() {
        @Override
        public SliceIdentifier getIdentifierOf(JavaClass c) {
            String[] parts = c.getPackageName().split("\\.");
            if (parts.length < 3) return SliceIdentifier.ignore();
            return SliceIdentifier.of(LEDGER.contains(parts[2]) ? "ledger" : parts[2]);
        }

        @Override
        public String getDescription() {
            return "parts of the app";
        }
    }).should().beFreeOfCycles();
}
