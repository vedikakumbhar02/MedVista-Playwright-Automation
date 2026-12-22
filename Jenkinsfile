pipeline {
    agent any

    parameters {
        choice(name: 'ENVIRONMENT', choices: ['QA', 'UAT', 'STAGING', 'DEV'], description: 'Target MedVista environment')
        choice(name: 'MODULE', choices: ['ALL', 'PATIENT_REGISTRATION', 'OPD', 'ADMISSION', 'INSURANCE', 'NURSING', 'PHARMACY', 'CLINICAL', 'BILLING', 'DISCHARGE'], description: 'Target hospital module to execute')
        choice(name: 'EXECUTION_TYPE', choices: ['SMOKE', 'REGRESSION', 'SELECTED_MODULE'], description: 'Suite type: SMOKE, REGRESSION, or SELECTED_MODULE')
        choice(name: 'BROWSER', choices: ['CHROMIUM', 'FIREFOX', 'WEBKIT'], description: 'Playwright browser engine')
        choice(name: 'EXECUTION_MODE', choices: ['SEQUENTIAL', 'PARALLEL'], description: 'Sequential (1 thread) or controlled Parallel (2 threads by class)')
        booleanParam(name: 'ALLOW_MUTATIONS', defaultValue: false, description: 'Allow mutating E2E tests (Patient Registration, IP Admission, Billing, Final Discharge)')
        string(name: 'TEST_CLASS', defaultValue: '', description: 'Optional: single test class name (e.g. IpAdmissionModuleTest) to run individually')
    }

    options {
        timestamps()
        timeout(time: 60, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '30'))
    }

    environment {
        PLAYWRIGHT_HEADLESS = 'true'
        MEDVISTA_ALLOW_MUTATIONS = "${params.ALLOW_MUTATIONS}"
    }

    stages {
        stage('Resolve Execution Plan') {
            steps {
                script {
                    env.ENV_LOWER = params.ENVIRONMENT.toLowerCase()
                    env.BROWSER_LOWER = params.BROWSER.toLowerCase()
                    env.TESTNG_PARALLEL = (params.EXECUTION_MODE == 'PARALLEL') ? 'classes' : 'none'
                    env.THREAD_COUNT = (params.EXECUTION_MODE == 'PARALLEL') ? '2' : '1'

                    def moduleSuites = [
                        'ALL'                  : 'src/test/resources/suites/all-tests.xml',
                        'PATIENT_REGISTRATION' : 'src/test/resources/suites/patient-registration.xml',
                        'OPD'                  : 'src/test/resources/suites/opd.xml',
                        'ADMISSION'            : 'src/test/resources/suites/admission.xml',
                        'INSURANCE'            : 'src/test/resources/suites/insurance.xml',
                        'NURSING'              : 'src/test/resources/suites/nursing.xml',
                        'PHARMACY'             : 'src/test/resources/suites/pharmacy.xml',
                        'CLINICAL'             : 'src/test/resources/suites/clinical.xml',
                        'BILLING'              : 'src/test/resources/suites/billing.xml',
                        'DISCHARGE'            : 'src/test/resources/suites/discharge.xml'
                    ]

                    if (params.EXECUTION_TYPE == 'SMOKE') {
                        env.SUITE_XML = 'src/test/resources/suites/smoke.xml'
                    } else if (params.EXECUTION_TYPE == 'REGRESSION' && params.MODULE == 'ALL') {
                        env.SUITE_XML = 'src/test/resources/suites/regression.xml'
                    } else {
                        env.SUITE_XML = moduleSuites[params.MODULE] ?: 'src/test/resources/suites/all-tests.xml'
                    }

                    echo "Execution Plan -> Env: ${env.ENV_LOWER} | Type: ${params.EXECUTION_TYPE} | Module: ${params.MODULE} | Suite: ${env.SUITE_XML} | Browser: ${env.BROWSER_LOWER} | Mode: ${params.EXECUTION_MODE} (threads=${env.THREAD_COUNT}) | Mutations: ${params.ALLOW_MUTATIONS}"
                }
            }
        }

        stage('Compile & Install Playwright Browser') {
            steps {
                script {
                    if (isUnix()) {
                        sh 'chmod +x mvnw && ./mvnw -B clean test-compile'
                        sh "./mvnw -B exec:java -e -Dexec.mainClass=\"com.microsoft.playwright.CLI\" -Dexec.args=\"install ${env.BROWSER_LOWER}\""
                    } else {
                        bat 'mvnw.cmd -B clean test-compile'
                        bat "mvnw.cmd -B exec:java -e -Dexec.mainClass=\"com.microsoft.playwright.CLI\" -Dexec.args=\"install ${env.BROWSER_LOWER}\""
                    }
                }
            }
        }

        stage('Execute Centralized TestNG Suite') {
            steps {
                withCredentials([
                    usernamePassword(credentialsId: 'medvista-admin-creds', usernameVariable: 'MEDVISTA_ADMIN_USER', passwordVariable: 'MEDVISTA_ADMIN_PASS'),
                    usernamePassword(credentialsId: 'medvista-doctor-creds', usernameVariable: 'MEDVISTA_DOCTOR_USER', passwordVariable: 'MEDVISTA_DOCTOR_PASS'),
                    usernamePassword(credentialsId: 'medvista-nurse-creds', usernameVariable: 'MEDVISTA_NURSE_USER', passwordVariable: 'MEDVISTA_NURSE_PASS')
                ]) {
                    script {
                        def testSelector = params.TEST_CLASS?.trim() ? "-Dtest=${params.TEST_CLASS.trim()}" : "-DsuiteXmlFile=${env.SUITE_XML}"
                        def cmd = "-B test -Ptestng ${testSelector} -Denv=${env.ENV_LOWER} -Dbrowser=${env.BROWSER_LOWER} -Dheadless=true -DexecutionMode=${params.EXECUTION_MODE} -DtestngParallel=${env.TESTNG_PARALLEL} -Dthreads=${env.THREAD_COUNT} -DallowMutations=${params.ALLOW_MUTATIONS}"
                        if (isUnix()) {
                            sh "./mvnw ${cmd}"
                        } else {
                            bat "mvnw.cmd ${cmd}"
                        }
                    }
                }
            }
        }
    }

    post {
        always {
            script {
                if (isUnix()) {
                    sh './mvnw -B allure:report || true'
                } else {
                    bat 'mvnw.cmd -B allure:report || exit /b 0'
                }
            }
            archiveArtifacts artifacts: 'target/allure-report/**, target/test-artifacts/**, target/logs/**', allowEmptyArchive: true
            junit testResults: 'target/surefire-reports/*.xml', allowEmptyResults: true
        }
    }
}
