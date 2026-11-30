package io.maestra.mobile_sdk.inapp.domain.models

import io.maestra.mobile_sdk.di.MaestraDI
import io.maestra.mobile_sdk.inapp.data.managers.SessionState
import io.maestra.mobile_sdk.inapp.data.managers.SessionStorageManager
import io.maestra.mobile_sdk.inapp.data.repositories.InAppTargetingErrorRepositoryImpl
import io.maestra.mobile_sdk.inapp.domain.interfaces.repositories.InAppSegmentationRepository
import io.maestra.mobile_sdk.inapp.domain.interfaces.repositories.MobileConfigRepository
import io.maestra.mobile_sdk.managers.MaestraEventManager
import io.maestra.mobile_sdk.models.InAppStub
import io.maestra.mobile_sdk.models.ProductSegmentationResponseStub
import com.google.gson.Gson
import io.mockk.*
import io.mockk.junit4.MockKRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewProductSegmentNodeTest {

    private val mockkMobileConfigRepository: MobileConfigRepository = mockk {
        every {
            runBlocking { getOperations() }
        } returns mapOf(
            OperationName.VIEW_PRODUCT to OperationSystemName("TestSystemNameProduct"),
            OperationName.VIEW_CATEGORY to OperationSystemName("TestSystemNameCategory"),
        )
    }

    private val mockkInAppSegmentationRepository: InAppSegmentationRepository = mockk()
    private val sessionState = SessionState()
    private val sessionStorageManagerMock = mockk<SessionStorageManager> { every { state } returns sessionState }
    private val inAppTargetingErrorRepositoryMock = mockk<InAppTargetingErrorRepositoryImpl>()

    @get:Rule
    val mockkRule = MockKRule(this)

    @Before
    fun onTestStart() = runTest {
        mockkObject(MaestraEventManager)
        MaestraEventManager.eventFlow.resetReplayCache()

        // mockk 'by maestraInject { }'
        mockkObject(MaestraDI)
        every { MaestraDI.appModule } returns mockk {
            every { mobileConfigRepository } returns mockkMobileConfigRepository
            every { inAppSegmentationRepository } returns mockkInAppSegmentationRepository
            every { gson } returns Gson()
            every { inAppTargetingErrorRepository } returns inAppTargetingErrorRepositoryMock
            every { sessionStorageManager } returns sessionStorageManagerMock
        }
    }

    @Test
    fun `hasOperationNode always true`() {
        assertTrue(InAppStub.viewProductSegmentNode.hasOperationNode())
    }

    @Test
    fun `hasGeoNode always false`() {
        assertFalse(InAppStub.viewProductSegmentNode.hasGeoNode())
    }

    @Test
    fun `hasSegmentationNode always false`() {
        assertFalse(InAppStub.viewProductSegmentNode.hasSegmentationNode())
    }

    @Test
    fun `hasProductSegmentationNode always true`() {
        assertTrue(InAppStub.viewProductSegmentNode.hasProductSegmentationNode())
    }

    @Test
    fun `check targeting positive success`() = runTest {
        val productSegmentation =
            setOf(
                ProductSegmentationResponseStub.getProductSegmentationResponseWrapper()
                    .copy(
                        productSegmentations = listOf(
                            ProductSegmentationResponseStub.getProductResponse().copy(
                                productList = listOf(
                                    ProductSegmentationResponseStub.getProductSegmentationsResponse()
                                        .copy(
                                            segmentationExternalId = "segmentationExternalId",
                                            segmentExternalId = "segmentExternalId"
                                        )
                                )
                            )
                        )
                    )
            )
        val body = """{
              "viewProduct": {
                "product": {
                  "ids": {
                    "website": "ProductRandomName",
                    "shop": "ProductRandomNameShop"
                  }
                }
              }
            }""".trimIndent()

        every {
            mockkInAppSegmentationRepository.getProductSegmentations("website" to "ProductRandomName")
        } returns productSegmentation

        val stub = InAppStub.viewProductSegmentNode.copy(
            type = "",
            kind = Kind.POSITIVE,
            segmentationExternalId = "segmentationExternalId",
            segmentExternalId = "segmentExternalId"
        )

        val data = TestTargetingData("viewProduct", body)
        assertTrue(stub.checkTargeting(data))
    }

    @Test
    fun `check targeting negative success`() = runTest {
        val productSegmentation =
            setOf(
                ProductSegmentationResponseStub.getProductSegmentationResponseWrapper()
                    .copy(
                        productSegmentations = listOf(
                            ProductSegmentationResponseStub.getProductResponse().copy(
                                productList = listOf(
                                    ProductSegmentationResponseStub.getProductSegmentationsResponse()
                                        .copy(
                                            segmentationExternalId = "segmentationExternalId",
                                            segmentExternalId = "segmentExternalId"
                                        )
                                )
                            )
                        )
                    )
            )
        val body = """{
              "viewProduct": {
                "product": {
                  "ids": {
                    "website": "ProductRandomName",
                    "shop": "ProductRandomNameShop"
                  }
                }
              }
            }""".trimIndent()

        every {
            mockkInAppSegmentationRepository.getProductSegmentations("website" to "ProductRandomName")
        } returns productSegmentation

        val stub = InAppStub.viewProductSegmentNode.copy(
            type = "",
            kind = Kind.NEGATIVE,
            segmentationExternalId = "segmentationExternalId",
            segmentExternalId = "otherSegmentExternalId"
        )

        val data = TestTargetingData("viewProduct", body)
        assertTrue(stub.checkTargeting(data))
    }

    @Test
    fun `check targeting negative error`() = runTest {
        val productSegmentation =
            setOf(
                ProductSegmentationResponseStub.getProductSegmentationResponseWrapper()
                    .copy(
                        productSegmentations = listOf(
                            ProductSegmentationResponseStub.getProductResponse().copy(
                                productList = listOf(
                                    ProductSegmentationResponseStub.getProductSegmentationsResponse()
                                        .copy(
                                            segmentationExternalId = "segmentationExternalId",
                                            segmentExternalId = "segmentExternalId"
                                        )
                                )
                            )
                        )
                    )
            )
        val body = """{
              "viewProduct": {
                "product": {
                  "ids": {
                    "website": "ProductRandomName",
                    "shop": "ProductRandomNameShop"
                  }
                }
              }
            }""".trimIndent()

        every {
            mockkInAppSegmentationRepository.getProductSegmentations("website" to "ProductRandomName")
        } returns productSegmentation

        val stub = InAppStub.viewProductSegmentNode.copy(
            type = "",
            kind = Kind.NEGATIVE,
            segmentationExternalId = "segmentationExternalId",
            segmentExternalId = "segmentExternalId"
        )

        val data = TestTargetingData("viewProduct", body)
        assertFalse(stub.checkTargeting(data))
    }

    @Test
    fun `check targeting positive error`() = runTest {
        val productSegmentation =
            setOf(
                ProductSegmentationResponseStub.getProductSegmentationResponseWrapper()
                    .copy(
                        productSegmentations = listOf(
                            ProductSegmentationResponseStub.getProductResponse().copy(
                                productList = listOf(
                                    ProductSegmentationResponseStub.getProductSegmentationsResponse()
                                        .copy(
                                            segmentationExternalId = "segmentationExternalId",
                                            segmentExternalId = "segmentExternalId"
                                        )
                                )
                            )
                        )
                    )
            )
        val body = """{
              "viewProduct": {
                "product": {
                  "ids": {
                    "website": "ProductRandomName",
                    "shop": "ProductRandomNameShop"
                  }
                }
              }
            }""".trimIndent()

        every {
            mockkInAppSegmentationRepository.getProductSegmentations("website" to "ProductRandomName")
        } returns productSegmentation

        val stub = InAppStub.viewProductSegmentNode.copy(
            type = "",
            kind = Kind.POSITIVE,
            segmentationExternalId = "segmentationExternalId",
            segmentExternalId = "otherSegmentExternalId"
        )

        val data = TestTargetingData("viewProduct", body)
        assertFalse(stub.checkTargeting(data))
    }

    @Test
    fun `getOperationsSet return viewProduct`() = runTest {
        assertEquals(
            setOf("TestSystemNameProduct"),
            InAppStub.viewProductSegmentNode.getOperationsSet()
        )
    }

    @Test
    fun `fetchTargetingInfo should only fetch segmentation for unprocessed or error products`() = runTest {
        val processedProducts = mutableMapOf(
            "website" to "successProduct" to ProductSegmentationFetchStatus.SEGMENTATION_FETCH_SUCCESS,
            "website" to "errorProduct" to ProductSegmentationFetchStatus.SEGMENTATION_FETCH_ERROR
        )
        sessionStorageManagerMock.state.processedProductSegmentations = processedProducts
        every { mockkInAppSegmentationRepository.getProductSegmentationFetched("website" to "successProduct") } returns ProductSegmentationFetchStatus.SEGMENTATION_FETCH_SUCCESS
        every { mockkInAppSegmentationRepository.getProductSegmentationFetched("website" to "errorProduct") } returns ProductSegmentationFetchStatus.SEGMENTATION_FETCH_ERROR
        every { mockkInAppSegmentationRepository.getProductSegmentationFetched("website" to "newProduct") } returns ProductSegmentationFetchStatus.SEGMENTATION_NOT_FETCHED

        val successProductBody = """{
            "viewProduct": {
                "product": {
                    "ids": {
                        "website": "successProduct"
                    }
                }
            }
        }""".trimIndent()

        val errorProductBody = """{
            "viewProduct": {
                "product": {
                    "ids": {
                        "website": "errorProduct"
                    }
                }
            }
        }""".trimIndent()

        val newProductBody = """{
            "viewProduct": {
                "product": {
                    "ids": {
                        "website": "newProduct"
                    }
                }
            }
        }""".trimIndent()

        val node = InAppStub.viewProductSegmentNode.copy(
            type = "",
            kind = Kind.POSITIVE,
            segmentationExternalId = "segmentationExternalId",
            segmentExternalId = "segmentExternalId"
        )
        node.fetchTargetingInfo(TestTargetingData("viewProduct", successProductBody))
        coVerify(exactly = 0) { mockkInAppSegmentationRepository.fetchProductSegmentation(any()) }

        node.fetchTargetingInfo(TestTargetingData("viewProduct", errorProductBody))
        coVerify(exactly = 1) {
            mockkInAppSegmentationRepository.fetchProductSegmentation(
                Pair("website", "errorProduct")
            )
        }

        node.fetchTargetingInfo(TestTargetingData("viewProduct", newProductBody))
        coVerify(exactly = 1) {
            mockkInAppSegmentationRepository.fetchProductSegmentation(
                Pair("website", "newProduct")
            )
        }
    }
}
