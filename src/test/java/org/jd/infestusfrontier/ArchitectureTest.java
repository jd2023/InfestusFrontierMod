package org.jd.infestusfrontier;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.simpleNameEndingWith;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The module rules of docs/ARCHITECTURE.md "Modules", checked on the compiled mod. */
class ArchitectureTest {
    private static final String ROOT = "org.jd.infestusfrontier";
    private static JavaClasses mod;
    /** Packages every feature may reach and that may reach every feature; the other rules govern them. */
    private static final Set<String> SHARED = Set.of("foundation", "core", "ui", "integration");

    /** Feature packages are slices; each integration adapter is a slice of its own. */
    private static final SliceAssignment FEATURES = new SliceAssignment() {
        @Override
        public SliceIdentifier getIdentifierOf(JavaClass javaClass) {
            String pkg = javaClass.getPackageName();
            if (!pkg.startsWith(ROOT + ".")) return SliceIdentifier.ignore();
            String[] parts = pkg.substring(ROOT.length() + 1).split("\\.");
            if (parts[0].equals("integration") && parts.length > 1)
                return SliceIdentifier.of("integration." + parts[1]);
            return SliceIdentifier.of(parts[0]);
        }

        @Override
        public String getDescription() {
            return "feature packages";
        }
    };

    @BeforeAll
    static void importMod() {
        mod = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .withImportOption(location -> !location.contains("/testMod/")) // the test mod is not the mod
                .importPackages(ROOT);
    }

    /** A rule over nothing passes; this proves the mod was imported. */
    @Test
    void theModWasImported() {
        assertTrue(mod.contain(ROOT + ".processing.ProcessingModule"), "processing imported");
        assertTrue(mod.contain(ROOT + ".integration.modonomicon.GuidePages"), "integration imported");
        assertTrue(mod.size() > 50, "more than a handful of classes: " + mod.size());
    }

    @Test
    void featurePackagesHaveNoCycles() {
        slices().assignedFrom(FEATURES).should().beFreeOfCycles().check(mod);
    }

    @Test
    void apiPackagesReachTheirImplementationOnlyThroughTheModule() {
        noClasses()
                .that()
                .resideInAPackage("..api..")
                .should()
                .dependOnClassesThat(resideInAPackage(ROOT + "..")
                        .and(not(resideInAnyPackage("..api..", "..foundation..", ROOT + ".core..", ROOT + ".ui..")))
                        .and(not(simpleNameEndingWith("Module"))))
                .check(mod);
    }

    /** The feature package {@code javaClass} belongs to; empty for the entry point, shared packages and other code. */
    private static Optional<String> featureOf(JavaClass javaClass) {
        String pkg = javaClass.getPackageName();
        if (!pkg.startsWith(ROOT + ".")) return Optional.empty();
        String feature = pkg.substring(ROOT.length() + 1).split("\\.")[0];
        return SHARED.contains(feature) ? Optional.empty() : Optional.of(feature);
    }

    /**
     * ARCHITECTURE "Modules": other features reach a feature only through its {@code api} package or the public
     * registrations of its Module class. Capabilities and events are declared in {@code api} packages.
     */
    @Test
    void featuresReachEachOtherOnlyThroughApiOrModule() {
        DescribedPredicate<JavaClass> publicSurface =
                resideInAPackage("..api..").or(declaredIn("Module"));
        classes()
                .should(new ArchCondition<JavaClass>("reach another feature only through its api package or Module") {
                    @Override
                    public void check(JavaClass origin, ConditionEvents events) {
                        Optional<String> from = featureOf(origin);
                        if (from.isEmpty()) return;
                        for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                            JavaClass target = dependency.getTargetClass().getBaseComponentType();
                            Optional<String> to = featureOf(target);
                            if (to.isEmpty() || to.equals(from) || publicSurface.test(target)) continue;
                            events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()));
                        }
                    }
                })
                .check(mod);
    }

    /** Every feature shares {@code foundation}, so it reaches none of them; a feature hands it what it needs. */
    @Test
    void foundationReachesNoFeature() {
        noClasses()
                .that()
                .resideInAPackage(ROOT + ".foundation..")
                .should()
                .dependOnClassesThat(resideInAPackage(ROOT + "..")
                        .and(not(resideInAnyPackage(ROOT, ROOT + ".foundation..", ROOT + ".core..", ROOT + ".ui.."))))
                .check(mod);
    }

    /** True for a class whose top-level class has a name ending with {@code suffix}; nested and anonymous ones count. */
    private static DescribedPredicate<JavaClass> declaredIn(String suffix) {
        return new DescribedPredicate<>("declared in a *" + suffix) {
            @Override
            public boolean test(JavaClass javaClass) {
                JavaClass top = javaClass;
                while (top.getEnclosingClass().isPresent())
                    top = top.getEnclosingClass().get();
                return top.getSimpleName().endsWith(suffix);
            }
        };
    }

    @Test
    void clientCodeStaysInItsPlaces() {
        noClasses()
                .that(not(resideInAnyPackage("..foundation.screen..", "..foundation.render..", "..integration.."))
                        .and(not(declaredIn("Screen")))
                        .and(not(declaredIn("Module"))))
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage("net.minecraft.client..", "net.neoforged.neoforge.client..", "com.mojang.blaze3d..")
                .check(mod);
    }

    @Test
    void blockEntitiesArePackagePrivate() {
        classes()
                .that()
                .haveSimpleNameEndingWith("BlockEntity")
                .should()
                .notBePublic()
                .check(mod);
    }

    /** ARCHITECTURE "Engine boundary": no static mutable state. A static field is a constant or a registration. */
    @Test
    void staticFieldsAreFinal() {
        fields().that().areStatic().should().beFinal().check(mod);
    }

    /** A final static field still holds mutable state when it is a per-thread value or an atomic. */
    @Test
    void staticFieldsHoldNoThreadLocalOrAtomic() {
        noFields()
                .that()
                .areStatic()
                .should()
                .haveRawType(assignableTo(ThreadLocal.class).or(resideInAPackage("java.util.concurrent.atomic")))
                .check(mod);
    }
}
