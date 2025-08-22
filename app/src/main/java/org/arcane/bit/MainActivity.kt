package org.arcane.bit

import android.R
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.InputType
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import java.io.*
import java.security.SecureRandom
import java.security.spec.KeySpec
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class MainActivity : AppCompatActivity() {

    private lateinit var filePathText: TextView
    private lateinit var passwordInput: EditText
    private lateinit var selectFileBtn: Button
    private lateinit var encryptBtn: Button
    private lateinit var decryptBtn: Button
    private lateinit var permissionBtn: Button
    private lateinit var statusText: TextView
    private lateinit var licenseText: TextView

    private var selectedFileUri: Uri? = null
    private var isEncryptMode: Boolean = true
    private var originalFileExtension: String = ""

    // Константы для шифрования
    private companion object {
        const val ALGORITHM = "AES/GCM/NoPadding"
        const val KEY_ALGORITHM = "PBKDF2WithHmacSHA512"
        const val KEY_LENGTH = 256
        const val ITERATION_COUNT = 131072
        const val SALT_LENGTH = 32
        const val IV_LENGTH = 12
        const val GCM_TAG_LENGTH = 16
        const val ENCRYPTED_FILE_EXTENSION = ".bcrpt"
    }

    // Регистрация для выбора файла
    private val filePickerResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                selectedFileUri = uri
                val fileName = getFileName(uri)
                originalFileExtension = getFileExtension(fileName)
                updateStatus("Выбран файл: $fileName")

                // Автоматически определяем режим по расширению файла
                if (fileName.endsWith(ENCRYPTED_FILE_EXTENSION)) {
                    isEncryptMode = false
                    updateStatus("Выбран зашифрованный файл. Готов к расшифровке.")
                } else {
                    isEncryptMode = true
                    updateStatus("Выбран файл для шифрования.")
                }
            }
        }
    }

    // Регистрация для выбора папки сохранения
    private val folderPickerResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                try {
                    // Используем DocumentFile для работы с папкой
                    val documentFile = DocumentFile.fromTreeUri(this, uri)
                    if (documentFile != null && documentFile.isDirectory) {
                        processFileWithDocumentFile(documentFile)
                    } else {
                        showError("Не удалось получить доступ к папке")
                    }
                } catch (e: Exception) {
                    showError("Ошибка доступа к папке")
                }
            }
        }
    }

    // Запрос MANAGE_EXTERNAL_STORAGE
    private val manageStorageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        updatePermissionStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Создаем UI программно с LinearLayout
        createUI()

        // Обновляем статус разрешений
        updatePermissionStatus()
    }

    private fun createUI() {
        // Создаем корневой layout - LinearLayout
        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(32, 32, 32, 32)
        }

        // Заголовок
        val titleText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 24
            }
            text = "Arcane's BitCrypt"
            textSize = 20f
        }

        // Статус разрешений
        statusText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            textSize = 14f
            text = "Выберите файл для начала работы"
        }

        // Поле для ввода пароля
        passwordInput = EditText(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            hint = "Введите пароль (минимум 12 символов)"
            inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        // Кнопка запроса разрешений
        permissionBtn = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            text = "Предоставить доступ к хранилищу"
            setOnClickListener { requestManageStoragePermission() }
        }

        // Кнопка выбора файла
        selectFileBtn = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            text = "Выбрать файл"
            setOnClickListener {
                if (hasManageExternalStorage()) {
                    openFilePicker()
                } else {
                    showError("Сначала предоставьте доступ к хранилищу")
                    requestManageStoragePermission()
                }
            }
        }

        // Горизонтальный layout для кнопок шифрования/расшифровки
        val actionLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            weightSum = 2f
        }

        // Кнопка шифрования
        encryptBtn = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginEnd = 8
            }
            text = "Зашифровать"
            setOnClickListener {
                if (hasManageExternalStorage()) {
                    if (selectedFileUri != null) {
                        isEncryptMode = true
                        openFolderPickerForSave()
                    } else {
                        showError("Сначала выберите файл")
                    }
                } else {
                    showError("Сначала предоставьте доступ к хранилищу")
                    requestManageStoragePermission()
                }
            }
        }

        // Кнопка расшифровки
        decryptBtn = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginStart = 8
            }
            text = "Расшифровать"
            setOnClickListener {
                if (hasManageExternalStorage()) {
                    if (selectedFileUri != null) {
                        isEncryptMode = false
                        openFolderPickerForSave()
                    } else {
                        showError("Сначала выберите файл")
                    }
                } else {
                    showError("Сначала предоставьте доступ к хранилищу")
                    requestManageStoragePermission()
                }
            }
        }

        actionLayout.addView(encryptBtn)
        actionLayout.addView(decryptBtn)

        // Текст лицензии
        licenseText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 32
            }
            text = "\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\n\nЛицензия MIT. Используйте свободно.\nGitHub: @arcanesbitcrypt\nv0.1"
            textSize = 12f
            setTextAppearance(R.style.TextAppearance_Material_Caption)
        }

        // Добавляем все элементы в корневой layout
        rootLayout.addView(titleText)
        rootLayout.addView(statusText)
        rootLayout.addView(passwordInput)
        rootLayout.addView(permissionBtn)
        rootLayout.addView(selectFileBtn)
        rootLayout.addView(actionLayout)
        rootLayout.addView(licenseText)

        setContentView(rootLayout)
    }

    private fun hasManageExternalStorage(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    private fun updatePermissionStatus() {
        if (hasManageExternalStorage()) {
            statusText.text = "Все разрешения предоставлены\n" +
                    "Можете начинать работу"
            permissionBtn.isEnabled = false
            permissionBtn.text = "Доступ предоставлен"
            selectFileBtn.isEnabled = true
            encryptBtn.isEnabled = true
            decryptBtn.isEnabled = true
        } else {
            statusText.text = "⚠️ Требуется доступ к хранилищу\n" +
                    "Нажмите кнопку ниже для предоставления прав"
            permissionBtn.isEnabled = true
            permissionBtn.text = "Предоставить доступ к хранилище"
            selectFileBtn.isEnabled = false
            encryptBtn.isEnabled = false
            decryptBtn.isEnabled = false
        }
    }

    private fun requestManageStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.data = Uri.parse("package:${packageName}")
                manageStorageLauncher.launch(intent)
            } catch (e: Exception) {
                showError("Не удалось открыть настройки: ${e.message}")
            }
        } else {
            showInfo("На вашей версии Android разрешения предоставлены автоматически")
        }
    }

    private fun openFilePicker() {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            filePickerResult.launch(intent)
        } catch (e: Exception) {
            showError("Ошибка при выборе файла: ${e.message}")
        }
    }

    private fun openFolderPickerForSave() {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            }
            folderPickerResult.launch(intent)
        } catch (e: Exception) {
            showError("Ошибка при выборе папки: ${e.message}")
        }
    }

    private fun generateRandomFileName(): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
        val randomName = (1..14)
            .map { chars[SecureRandom().nextInt(chars.length)] }
            .joinToString("")
        return randomName + ENCRYPTED_FILE_EXTENSION
    }

    private fun processFileWithDocumentFile(documentFile: DocumentFile) {
        if (selectedFileUri == null) {
            showError("Файл не выбран")
            return
        }

        val password = passwordInput.text.toString()
        if (password.length < 12 && isEncryptMode) {
            showError("Пароль должен содержать не менее 12 символов")
            return
        }

        if (!isEncryptMode && password.isEmpty()) {
            showError("Введите пароль для расшифровки")
            return
        }

        var outputFile: DocumentFile? = null

        try {
            contentResolver.openInputStream(selectedFileUri!!)?.use { inputStream ->
                val fileName = getFileName(selectedFileUri!!)

                if (isEncryptMode) {
                    // ШИФРОВАНИЕ
                    val outputFileName = generateRandomFileName()
                    outputFile = documentFile.createFile("application/octet-stream", outputFileName)

                    if (outputFile != null) {
                        contentResolver.openOutputStream(outputFile.uri)?.use { outputStream ->
                            val salt = ByteArray(SALT_LENGTH).apply {
                                SecureRandom().nextBytes(this)
                            }
                            val iv = ByteArray(IV_LENGTH).apply {
                                SecureRandom().nextBytes(this)
                            }

                            // Записываем соль и IV
                            outputStream.write(salt)
                            outputStream.write(iv)

                            // Записываем оригинальное расширение
                            val extensionBytes = originalFileExtension.toByteArray(Charsets.UTF_8)
                            val extensionLength = extensionBytes.size
                            // Записываем длину расширения (2 байта)
                            outputStream.write(extensionLength shr 8 and 0xFF)
                            outputStream.write(extensionLength and 0xFF)
                            // Записываем само расширение
                            outputStream.write(extensionBytes)

                            // Генерируем ключ
                            val key = generateKey(password, salt)

                            // Шифруем
                            val cipher = Cipher.getInstance(ALGORITHM)
                            val parameterSpec = GCMParameterSpec(GCM_TAG_LENGTH * 8, iv)
                            cipher.init(Cipher.ENCRYPT_MODE, key, parameterSpec)

                            CipherOutputStream(outputStream, cipher).use { cos ->
                                inputStream.copyTo(cos)
                            }
                        }

                        showSuccess("Файл '$fileName' успешно зашифрован!\nСохранен как: $outputFileName")
                    } else {
                        showError("Не удалось создать файл в выбранной папке")
                    }

                } else {
                    // РАСШИФРОВКА
                    if (!fileName.endsWith(ENCRYPTED_FILE_EXTENSION)) {
                        showError("Это не зашифрованный файл BitCrypt")
                        return
                    }

                    var decryptionSuccessful = false
                    var originalExtension = ""

                    // Сначала читаем метаданные без расшифровки
                    val salt = ByteArray(SALT_LENGTH)
                    val iv = ByteArray(IV_LENGTH)

                    if (inputStream.read(salt) != SALT_LENGTH || inputStream.read(iv) != IV_LENGTH) {
                        throw IOException("Неверный формат зашифрованного файла")
                    }

                    // Читаем длину расширения (2 байта)
                    val lengthByte1 = inputStream.read()
                    val lengthByte2 = inputStream.read()
                    if (lengthByte1 == -1 || lengthByte2 == -1) {
                        throw IOException("Неверный формат зашифрованного файла: не удалось прочитать длину расширения")
                    }
                    val extensionLength = (lengthByte1 shl 8) or lengthByte2

                    // Читаем само расширение
                    val extensionBytes = ByteArray(extensionLength)
                    if (inputStream.read(extensionBytes) != extensionLength) {
                        throw IOException("Неверный формат зашифрованного файла: не удалось прочитать расширение")
                    }
                    originalExtension = String(extensionBytes, Charsets.UTF_8)

                    // Генерируем ключ из пароля
                    val key = generateKey(password, salt)

                    // Создаем выходной файл с правильным расширением
                    val outputFileName = "decrypted_${System.currentTimeMillis()}$originalExtension"
                    outputFile = documentFile.createFile("application/octet-stream", outputFileName)

                    if (outputFile != null) {
                        contentResolver.openOutputStream(outputFile.uri)?.use { outputStream ->
                            // Расшифровываем оставшиеся данные
                            val cipher = Cipher.getInstance(ALGORITHM)
                            val parameterSpec = GCMParameterSpec(GCM_TAG_LENGTH * 8, iv)
                            cipher.init(Cipher.DECRYPT_MODE, key, parameterSpec)

                            CipherInputStream(inputStream, cipher).use { cis ->
                                cis.copyTo(outputStream)
                            }
                        }

                        decryptionSuccessful = true
                    }

                    if (decryptionSuccessful) {
                        showSuccess("Файл успешно расшифрован!\nСохранен как: $outputFileName")
                    } else {
                        // Удаляем файл если расшифровка не удалась
                        outputFile?.delete()
                        throw BadPaddingException("Неверный пароль")
                    }
                }

                resetSelection()
            }
        } catch (e: BadPaddingException) {
            // Удаляем файл если пароль неверный
            outputFile?.delete()
            showError("Ошибка: Неверный пароль. Файл не сохранен.")
        } catch (e: Exception) {
            // Удаляем файл при любой другой ошибке
            outputFile?.delete()
            val errorMsg = if (isEncryptMode) {
                "Ошибка шифрования: ${e.message}"
            } else {
                "Ошибка расшифровки: ${e.message}"
            }
            showError("$errorMsg\nФайл не сохранен.")
        }
    }

    private fun getFileName(uri: Uri): String {
        return try {
            var result: String? = null
            if (uri.scheme == "content") {
                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index != -1) result = cursor.getString(index)
                    }
                }
            }
            result ?: uri.lastPathSegment ?: "файл"
        } catch (e: Exception) {
            "файл"
        }
    }

    private fun getFileExtension(fileName: String): String {
        val lastDotIndex = fileName.lastIndexOf('.')
        return if (lastDotIndex != -1 && lastDotIndex < fileName.length - 1) {
            fileName.substring(lastDotIndex)
        } else {
            ""
        }
    }

    private fun generateKey(password: String, salt: ByteArray): SecretKey {
        val spec: KeySpec = PBEKeySpec(password.toCharArray(), salt, ITERATION_COUNT, KEY_LENGTH)
        val factory = SecretKeyFactory.getInstance(KEY_ALGORITHM)
        val tmp = factory.generateSecret(spec)
        return SecretKeySpec(tmp.encoded, "AES")
    }

    private fun resetSelection() {
        selectedFileUri = null
        passwordInput.text.clear()
        originalFileExtension = ""
        updateStatus("Готов к работе. Выберите файл")
    }

    private fun updateStatus(message: String) {
        statusText.text = message
    }

    private fun showError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun showSuccess(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun showInfo(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}