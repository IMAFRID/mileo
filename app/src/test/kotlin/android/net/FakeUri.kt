package android.net

/**
 * Minimal JVM-safe [Uri] implementation for unit tests where `android.net.Uri.parse` returns null
 * under `unitTests.isReturnDefaultValues = true`.
 */
class FakeUri(
  private val uriString: String,
  private val uriScheme: String? = "file",
  private val uriAuthority: String? = null,
  private val uriPath: String? = "/scans/test.jpg",
) : Uri() {

  override fun buildUpon(): Builder = Builder()

  override fun getAuthority(): String? = uriAuthority

  override fun getEncodedAuthority(): String? = uriAuthority

  override fun getEncodedFragment(): String? = null

  override fun getEncodedPath(): String? = uriPath

  override fun getEncodedQuery(): String? = null

  override fun getEncodedSchemeSpecificPart(): String? = uriPath

  override fun getEncodedUserInfo(): String? = null

  override fun getFragment(): String? = null

  override fun getHost(): String? = uriAuthority

  override fun getLastPathSegment(): String? = uriPath?.substringAfterLast('/')

  override fun getPath(): String? = uriPath

  override fun getPathSegments(): MutableList<String> =
    uriPath?.trim('/')?.split('/')?.filter { it.isNotEmpty() }?.toMutableList() ?: mutableListOf()

  override fun getPort(): Int = -1

  override fun getQuery(): String? = null

  override fun getScheme(): String? = uriScheme

  override fun getSchemeSpecificPart(): String? = uriPath

  override fun getUserInfo(): String? = null

  override fun isHierarchical(): Boolean = true

  override fun isRelative(): Boolean = uriScheme == null

  override fun toString(): String = uriString

  override fun describeContents(): Int = 0

  override fun writeToParcel(dest: android.os.Parcel, flags: Int) = Unit
}

fun fakeFileUri(path: String = "/scans/test.jpg"): Uri =
  FakeUri(uriString = "file://$path", uriScheme = "file", uriPath = path)
