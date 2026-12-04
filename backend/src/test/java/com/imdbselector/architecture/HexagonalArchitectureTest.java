package com.imdbselector.architecture;

import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.model.Person;
import com.imdbselector.domain.model.StreamingService;
import com.imdbselector.domain.model.Studio;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.CrewMember;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.RegionalAvailability;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.StreamingOffer;
import com.imdbselector.domain.valueobject.UserId;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "com.imdbselector", importOptions = ImportOption.DoNotIncludeTests.class)
public class HexagonalArchitectureTest {

    @ArchTest
    static final ArchRule domain_must_not_depend_on_application_or_infrastructure =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..application..", "..infrastructure..");

    @ArchTest
    static final ArchRule domain_must_not_depend_on_frameworks_or_awt =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "io.javalin..",
                            "org.jooq..",
                            "java.sql..",
                            "javax.sql..",
                            "java.awt..",
                            "javax.swing..",
                            "org.slf4j..",
                            "com.fasterxml.jackson.."
                    );

    @ArchTest
    static final ArchRule application_must_not_depend_on_infrastructure =
            noClasses()
                    .that().resideInAPackage("..application..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("..infrastructure..")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule http_adapters_must_not_depend_on_outbound_adapters =
            noClasses()
                    .that().resideInAPackage("..infrastructure.adapter.in.http..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("..infrastructure.adapter.out..");

    @ArchTest
    static final ArchRule shared_catalog_models_must_not_depend_on_user_id =
            noClasses()
                    .that().haveFullyQualifiedName(MediaDetails.class.getName())
                    .or().haveFullyQualifiedName(CatalogEnrichment.class.getName())
                    .or().haveFullyQualifiedName(Franchise.class.getName())
                    .or().haveFullyQualifiedName(Person.class.getName())
                    .or().haveFullyQualifiedName(Studio.class.getName())
                    .or().haveFullyQualifiedName(StreamingService.class.getName())
                    .or().haveFullyQualifiedName(Tag.class.getName())
                    .or().haveFullyQualifiedName(CommunityTag.class.getName())
                    .or().haveFullyQualifiedName(CastMember.class.getName())
                    .or().haveFullyQualifiedName(CrewMember.class.getName())
                    .or().haveFullyQualifiedName(RegionalAvailability.class.getName())
                    .or().haveFullyQualifiedName(StreamingOffer.class.getName())
                    .or().haveFullyQualifiedName(SeriesRun.class.getName())
                    .or().haveFullyQualifiedName(FranchisePlacement.class.getName())
                    .should().dependOnClassesThat()
                    .haveFullyQualifiedName(UserId.class.getName());
}
